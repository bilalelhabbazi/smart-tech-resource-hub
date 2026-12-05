package ma.isga.sth.service;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import ma.isga.sth.domain.*;
import ma.isga.sth.domain.Enums.RecoSlot;
import ma.isga.sth.dto.RecoDtos.*;
import ma.isga.sth.dto.ResourceDtos.ResourceCard;
import ma.isga.sth.repo.*;
import ma.isga.sth.service.RecommendationConfigService.Resolution;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Chaîne de recommandation (§5.2) côté backend :
 * configuration → résolution du modèle → appel ML (candidats, scores, reclassement) → filtrage →
 * repli éventuel → journalisation de l'impression (traçabilité modèle/version/liste).
 */
@Service
public class RecommendationService {
    private static final Logger log = LoggerFactory.getLogger(RecommendationService.class);
    private static final Set<RecoSlot> GLOBAL_SLOTS = EnumSet.of(RecoSlot.POPULAR, RecoSlot.TRENDING, RecoSlot.BY_TECHNOLOGY);

    private final RecommendationConfigService configService;
    private final MlClient ml;
    private final ResourceService resourceService;
    private final ResourceRepository resources;
    private final ResourceProgressRepository progress;
    private final FavoriteRepository favorites;
    private final UserEventRepository events;
    private final RecommendationImpressionRepository impressions;
    private final MeterRegistry metrics;

    public RecommendationService(RecommendationConfigService configService, MlClient ml, ResourceService resourceService,
                                 ResourceRepository resources, ResourceProgressRepository progress,
                                 FavoriteRepository favorites, UserEventRepository events,
                                 RecommendationImpressionRepository impressions, MeterRegistry metrics) {
        this.configService = configService;
        this.ml = ml;
        this.resourceService = resourceService;
        this.resources = resources;
        this.progress = progress;
        this.favorites = favorites;
        this.events = events;
        this.impressions = impressions;
        this.metrics = metrics;
    }

    private record Scored(Long id, double score, String reason) {}

    public RecommendationResponse recommend(RecoSlot slot, Long userId, String sessionId, Long resourceId,
                                            String technology, Integer limit) {
        long start = System.nanoTime();
        RecommendationConfig cfg = configService.get(slot);
        int topN = limit != null ? Math.max(1, Math.min(limit, 50)) : cfg.getTopN();
        if (slot == RecoSlot.SIMILAR && resourceId == null) throw ApiException.badRequest("resourceId requis pour SIMILAR");
        if (slot == RecoSlot.BY_TECHNOLOGY && (technology == null || technology.isBlank()))
            throw ApiException.badRequest("technology requis pour BY_TECHNOLOGY");

        Resolution res = configService.resolve(cfg);
        List<Long> exclude = exclusions(slot, userId, resourceId, cfg);
        boolean fallback = false;
        String model = res.model();
        String version = res.version();
        List<Scored> scored;

        try {
            scored = compute(slot, res.model(), res.version(), cfg, userId, resourceId, technology, topN, exclude);
            if (scored.isEmpty() && !res.model().equals(cfg.getDefaultModel()) && !isLocal(res.model())) {
                // Liste vide (ex. démarrage à froid) : on bascule sur la configuration par défaut
                Resolution def = configService.resolveDefault(cfg, "Liste vide → modèle par défaut");
                scored = compute(slot, def.model(), def.version(), cfg, userId, resourceId, technology, topN, exclude);
                model = def.model();
                version = def.version();
                fallback = true;
            }
        } catch (Exception e) {
            log.warn("Recommandation {} via {} indisponible : {} — repli local", slot, res.model(), e.getMessage());
            scored = localFallback(slot, userId, resourceId, technology, topN, exclude, cfg);
            model = "fallback_popularity";
            version = null;
            fallback = true;
        }

        scored = scored.stream().filter(s -> s.score() >= cfg.getMinScore() || s.score() == 0).limit(topN).toList();
        Map<Long, ResourceCard> cards = resourceService.cardsInOrder(scored.stream().map(Scored::id).toList()).stream()
                .collect(Collectors.toMap(ResourceCard::id, c -> c, (a, b) -> a, LinkedHashMap::new));
        List<Scored> kept = scored.stream().filter(s -> cards.containsKey(s.id())).toList();
        List<RecommendedItem> items = IntStream.range(0, kept.size())
                .mapToObj(i -> new RecommendedItem(cards.get(kept.get(i).id()), round(kept.get(i).score()), kept.get(i).reason(), i))
                .toList();

        UUID requestId = UUID.randomUUID();
        int latency = (int) ((System.nanoTime() - start) / 1_000_000);
        if (!items.isEmpty()) {
            RecommendationImpression imp = new RecommendationImpression();
            imp.setRequestId(requestId);
            imp.setUserId(userId);
            imp.setSessionId(sessionId);
            imp.setSlot(slot.name());
            imp.setMode(res.mode().name());
            imp.setModelName(model);
            imp.setModelVersion(version);
            imp.setFallback(fallback);
            imp.setResourceIds(kept.stream().map(s -> String.valueOf(s.id())).collect(Collectors.joining(",")));
            imp.setLatencyMs(latency);
            impressions.save(imp);
        }
        metrics.counter("sth_recommendation_requests_total", "slot", slot.name(), "model", model).increment();
        if (fallback) metrics.counter("sth_recommendation_fallback_total", "slot", slot.name()).increment();
        Timer.builder("sth_recommendation_latency").tag("slot", slot.name()).publishPercentileHistogram()
                .register(metrics).record(java.time.Duration.ofMillis(latency));

        return new RecommendationResponse(requestId, slot, res.mode(), model, version, fallback, items);
    }

    private List<Scored> compute(RecoSlot slot, String model, String version, RecommendationConfig cfg, Long userId,
                                 Long resourceId, String technology, int topN, List<Long> exclude) {
        if (model.equals("recency")) {
            return resources.findNewest(Enums.ResourceStatus.ACTIVE, PageRequest.of(0, topN + exclude.size())).stream()
                    .filter(r -> !exclude.contains(r.getId()))
                    .map(r -> new Scored(r.getId(), 0, "Ajouté récemment")).toList();
        }
        if (model.equals("progress")) {
            if (userId == null) return List.of();
            return progress.findByUserIdAndStatusOrderByUpdatedAtDesc(userId, Enums.ProgressStatus.IN_PROGRESS,
                            PageRequest.of(0, topN)).stream()
                    .map(p -> new Scored(p.getResource().getId(), p.getPercent() / 100.0, "En cours : " + p.getPercent() + " %"))
                    .toList();
        }
        Map<String, Object> params = new HashMap<>();
        params.put("weights", configService.weights(cfg));
        params.put("time_window_days", cfg.getTimeWindowDays());
        params.put("diversity", cfg.getDiversity());
        params.put("freshness", cfg.getFreshness());
        params.put("min_score", cfg.getMinScore());
        MlRecommendRequest req = new MlRecommendRequest(GLOBAL_SLOTS.contains(slot) ? null : userId, slot.name(), model,
                version, topN, resourceId, technology, exclude, params);
        MlRecommendResponse r = GLOBAL_SLOTS.contains(slot) ? ml.recommendGlobal(req) : ml.recommend(req);
        if (r == null || r.items() == null) return List.of();
        return r.items().stream().map(i -> new Scored(i.resourceId(), i.score(), i.reason())).toList();
    }

    /** Repli local quand le service ML ne répond pas : popularité pondérée, puis contenu proche, puis nouveautés. */
    private List<Scored> localFallback(RecoSlot slot, Long userId, Long resourceId, String technology, int topN,
                                       List<Long> exclude, RecommendationConfig cfg) {
        List<Scored> out = new ArrayList<>();
        Set<Long> seen = new HashSet<>(exclude);
        switch (slot) {
            case CONTINUE -> {
                return compute(slot, "progress", null, cfg, userId, resourceId, technology, topN, exclude);
            }
            case NEW -> {
                return compute(slot, "recency", null, cfg, userId, resourceId, technology, topN, exclude);
            }
            case SIMILAR -> resources.findDetailedById(resourceId).ifPresent(r -> {
                var techIds = r.getTechnologies().stream().map(Technology::getId).toList();
                if (!techIds.isEmpty()) {
                    resources.findSharingTechnologies(Enums.ResourceStatus.ACTIVE, resourceId, techIds, PageRequest.of(0, topN * 2))
                            .forEach(x -> { if (seen.add(x.getId())) out.add(new Scored(x.getId(), 0.5, "Même technologie")); });
                }
            });
            case BY_TECHNOLOGY -> resources.findByTechnologySlug(Enums.ResourceStatus.ACTIVE,
                            Slugs.slugify(technology), PageRequest.of(0, topN * 2))
                    .forEach(x -> { if (seen.add(x.getId())) out.add(new Scored(x.getId(), 0.5, "Technologie : " + technology)); });
            default -> { }
        }
        if (out.size() < topN) {
            Instant since = Instant.now().minus(cfg.getTimeWindowDays(), ChronoUnit.DAYS);
            for (Object[] row : events.popularSince(since, topN * 3)) {
                Long id = ((Number) row[0]).longValue();
                if (seen.add(id)) out.add(new Scored(id, ((Number) row[1]).doubleValue(), "Populaire"));
            }
        }
        if (out.size() < topN) {
            resources.findNewest(Enums.ResourceStatus.ACTIVE, PageRequest.of(0, topN * 2))
                    .forEach(r -> { if (seen.add(r.getId())) out.add(new Scored(r.getId(), 0, "Nouveauté")); });
        }
        return out.stream().limit(topN).toList();
    }

    private List<Long> exclusions(RecoSlot slot, Long userId, Long resourceId, RecommendationConfig cfg) {
        Set<Long> ex = new LinkedHashSet<>();
        if (resourceId != null) ex.add(resourceId);
        if (userId != null && slot == RecoSlot.FOR_YOU) {
            ex.addAll(favorites.findResourceIdsByUserId(userId));
            if (cfg.getExcludeSeenDays() > 0) {
                ex.addAll(events.recentlySeen(userId, Instant.now().minus(cfg.getExcludeSeenDays(), ChronoUnit.DAYS),
                        List.of(Enums.EventType.VIEW, Enums.EventType.OUTBOUND_CLICK)));
            }
        }
        return new ArrayList<>(ex);
    }

    private static boolean isLocal(String model) {
        return model.equals("recency") || model.equals("progress");
    }

    private static double round(double v) {
        return Math.round(v * 10000) / 10000.0;
    }
}
