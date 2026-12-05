package ma.isga.sth.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import ma.isga.sth.config.AppProperties;
import ma.isga.sth.domain.*;
import ma.isga.sth.domain.Enums.RecoMode;
import ma.isga.sth.domain.Enums.RecoSlot;
import ma.isga.sth.dto.RecoDtos.*;
import ma.isga.sth.repo.*;
import ma.isga.sth.security.CurrentUser;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

/**
 * Pilotage administrateur du moteur (§5.3) et résolution du modèle effectif selon les trois modes :
 * <ul>
 *   <li>MANUAL : modèle et version choisis explicitement (version validée obligatoire pour un modèle entraîné) ;</li>
 *   <li>DEFAULT : configuration stable de référence, utilisée aussi comme repli ;</li>
 *   <li>AUTO : meilleur modèle VALIDÉ compatible avec le slot et les données disponibles, sinon repli sur DEFAULT.</li>
 * </ul>
 */
@Service
public class RecommendationConfigService {
    public static final List<Enums.EventType> NON_INTERACTIONS = List.of(Enums.EventType.IMPRESSION, Enums.EventType.SEARCH);

    private final RecommendationConfigRepository configs;
    private final RecommendationConfigHistoryRepository history;
    private final ModelVersionRepository models;
    private final ModelEvaluationRepository evaluations;
    private final UserEventRepository events;
    private final AuditService audit;
    private final AppProperties props;
    private final ObjectMapper mapper;

    private volatile long[] dataStatsCache = null;
    private volatile long dataStatsAt = 0;

    public record Resolution(String model, String version, RecoMode mode, String reason) {}

    public RecommendationConfigService(RecommendationConfigRepository configs, RecommendationConfigHistoryRepository history,
                                       ModelVersionRepository models, ModelEvaluationRepository evaluations,
                                       UserEventRepository events, AuditService audit, AppProperties props, ObjectMapper mapper) {
        this.configs = configs;
        this.history = history;
        this.models = models;
        this.evaluations = evaluations;
        this.events = events;
        this.audit = audit;
        this.props = props;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public RecommendationConfig get(RecoSlot slot) {
        return configs.findById(slot).orElseThrow(() -> ApiException.notFound("Configuration " + slot));
    }

    @Transactional(readOnly = true)
    public List<ConfigDto> list() {
        return Arrays.stream(RecoSlot.values()).map(s -> configs.findById(s).orElse(null))
                .filter(Objects::nonNull).map(this::toDto).toList();
    }

    @CacheEvict(cacheNames = ma.isga.sth.config.CacheConfig.RECO_GLOBAL, allEntries = true)
    @Transactional
    public ConfigDto update(RecoSlot slot, ConfigUpdate req) {
        RecommendationConfig c = get(slot);
        ModelCatalog.Spec chosen = ModelCatalog.get(req.modelName());
        ModelCatalog.Spec def = ModelCatalog.get(req.defaultModel());
        if (!chosen.slots().contains(slot)) throw ApiException.badRequest(req.modelName() + " n'est pas compatible avec " + slot);
        if (!def.slots().contains(slot)) throw ApiException.badRequest(req.defaultModel() + " n'est pas compatible avec " + slot);

        // Activation contrôlée : en manuel, un modèle entraîné doit disposer d'une version VALIDÉE
        if (req.mode() == RecoMode.MANUAL && chosen.needsTraining()) {
            if (req.modelVersion() != null && !req.modelVersion().isBlank()) {
                ModelVersion mv = models.findByModelNameAndVersion(req.modelName(), req.modelVersion())
                        .orElseThrow(() -> ApiException.badRequest("Version inconnue : " + req.modelVersion()));
                if (mv.getStatus() != Enums.ModelStatus.VALIDATED)
                    throw ApiException.badRequest("La version " + req.modelVersion() + " n'est pas validée (" + mv.getStatus() + ")");
            } else if (latestValidated(req.modelName()).isEmpty()) {
                throw ApiException.badRequest("Aucune version validée pour " + req.modelName() + " : entraînez et validez un modèle d'abord");
            }
        }
        if (req.weights() != null) {
            for (var w : req.weights().entrySet()) {
                if (w.getValue() == null || w.getValue() < 0 || w.getValue() > 1)
                    throw ApiException.badRequest("Poids invalide pour " + w.getKey() + " (attendu entre 0 et 1)");
            }
        }

        String old = snapshot(c);
        c.setMode(req.mode());
        c.setModelName(req.modelName());
        c.setModelVersion(req.modelVersion() == null || req.modelVersion().isBlank() ? null : req.modelVersion());
        c.setDefaultModel(req.defaultModel());
        c.setTopN(req.topN());
        c.setWeights(req.weights() == null || req.weights().isEmpty() ? null : write(req.weights()));
        c.setTimeWindowDays(req.timeWindowDays());
        c.setDiversity(req.diversity());
        c.setFreshness(req.freshness());
        c.setMinScore(req.minScore());
        c.setExcludeSeenDays(req.excludeSeenDays());
        String actor = CurrentUser.get().map(u -> u.email()).orElse("system");
        c.setUpdatedBy(actor);
        c.setUpdatedAt(Instant.now());

        RecommendationConfigHistory h = new RecommendationConfigHistory();
        h.setSlot(slot.name());
        h.setChangedBy(actor);
        h.setOldConfig(old);
        h.setNewConfig(snapshot(c));
        h.setReason(req.reason());
        history.save(h);
        audit.log("RECO_CONFIG_UPDATE", slot.name(), req.reason());
        return toDto(c);
    }

    @Transactional(readOnly = true)
    public List<ConfigHistoryDto> history(String slot, int page, int size) {
        var p = slot == null || slot.isBlank()
                ? history.findAllByOrderByChangedAtDesc(PageRequest.of(page, size))
                : history.findBySlotOrderByChangedAtDesc(slot, PageRequest.of(page, size));
        return p.getContent().stream().map(h -> new ConfigHistoryDto(h.getId(), h.getSlot(), h.getChangedBy(),
                h.getChangedAt(), h.getOldConfig(), h.getNewConfig(), h.getReason())).toList();
    }

    // ---------------------------------------------------------------- résolution
    public Resolution resolve(RecommendationConfig c) {
        return switch (c.getMode()) {
            case MANUAL -> resolveManual(c);
            case DEFAULT -> resolveDefault(c, "Mode par défaut");
            case AUTO -> resolveAuto(c);
        };
    }

    private Resolution resolveManual(RecommendationConfig c) {
        ModelCatalog.Spec s = ModelCatalog.get(c.getModelName());
        if (!s.needsTraining()) return new Resolution(s.name(), null, RecoMode.MANUAL, "Choix manuel");
        if (c.getModelVersion() != null) {
            Optional<ModelVersion> mv = models.findByModelNameAndVersion(c.getModelName(), c.getModelVersion())
                    .filter(m -> m.getStatus() == Enums.ModelStatus.VALIDATED);
            if (mv.isPresent()) return new Resolution(s.name(), c.getModelVersion(), RecoMode.MANUAL, "Choix manuel (version épinglée)");
            return resolveDefault(c, "Version manuelle non validée → repli par défaut");
        }
        return latestValidated(s.name())
                .map(mv -> new Resolution(s.name(), mv.getVersion(), RecoMode.MANUAL, "Choix manuel (dernière version validée)"))
                .orElseGet(() -> resolveDefault(c, "Aucune version validée → repli par défaut"));
    }

    Resolution resolveDefault(RecommendationConfig c, String reason) {
        ModelCatalog.Spec s = ModelCatalog.get(c.getDefaultModel());
        if (!s.needsTraining()) return new Resolution(s.name(), null, RecoMode.DEFAULT, reason);
        Optional<ModelVersion> mv = models.findFirstByModelNameAndIsDefaultTrue(s.name())
                .filter(m -> m.getStatus() == Enums.ModelStatus.VALIDATED)
                .or(() -> latestValidated(s.name()));
        if (mv.isPresent()) return new Resolution(s.name(), mv.get().getVersion(), RecoMode.DEFAULT, reason);
        // Ultime repli : un modèle heuristique compatible, toujours disponible
        String baseline = c.getSlot() == RecoSlot.SIMILAR ? "content" : "popularity";
        return new Resolution(baseline, null, RecoMode.DEFAULT, reason + " (aucune version validée de " + s.name() + ", baseline " + baseline + ")");
    }

    private Resolution resolveAuto(RecommendationConfig c) {
        boolean collabOk = collaborativeDataSufficient();
        Resolution best = null;
        double bestScore = -1;
        for (ModelCatalog.Spec s : ModelCatalog.MODELS.values()) {
            if (!s.slots().contains(c.getSlot()) || !s.needsTraining()) continue;
            if (s.collaborative() && !collabOk) continue;           // pas assez d'interactions
            Optional<ModelVersion> mv = latestValidated(s.name());   // jamais de modèle non validé
            if (mv.isEmpty()) continue;
            double ndcg = evaluations.findFirstByModelVersionIdAndK(mv.get().getId(), 10)
                    .map(e -> e.getNdcgAtK() == null ? 0.0 : e.getNdcgAtK()).orElse(0.0);
            if (ndcg > bestScore) {
                bestScore = ndcg;
                best = new Resolution(s.name(), mv.get().getVersion(), RecoMode.AUTO,
                        String.format(Locale.ROOT, "Automatique : meilleur NDCG@10 validé (%.4f)%s", ndcg,
                                collabOk ? "" : ", modèles collaboratifs exclus (données insuffisantes)"));
            }
        }
        return best != null ? best : resolveDefault(c, "Automatique : aucun modèle validé éligible → repli par défaut");
    }

    Optional<ModelVersion> latestValidated(String modelName) {
        return models.findFirstByModelNameAndStatusOrderByTrainedAtDesc(modelName, Enums.ModelStatus.VALIDATED);
    }

    /** [interactions, utilisateurs] — mis en cache 5 minutes. */
    public long[] dataStats() {
        long now = System.currentTimeMillis();
        if (dataStatsCache == null || now - dataStatsAt > 300_000) {
            dataStatsCache = new long[]{events.countInteractions(NON_INTERACTIONS), events.countDistinctUsers()};
            dataStatsAt = now;
        }
        return dataStatsCache;
    }

    public boolean collaborativeDataSufficient() {
        long[] s = dataStats();
        return s[0] >= props.ml().minInteractionsCollab() && s[1] >= props.ml().minUsersCollab();
    }

    public Map<String, Double> weights(RecommendationConfig c) {
        if (c.getWeights() == null) return Map.of();
        try {
            return mapper.readValue(c.getWeights(), new TypeReference<Map<String, Double>>() {});
        } catch (Exception e) {
            return Map.of();
        }
    }

    ConfigDto toDto(RecommendationConfig c) {
        Resolution r = resolve(c);
        return new ConfigDto(c.getSlot(), c.getMode(), c.getModelName(), c.getModelVersion(), c.getDefaultModel(),
                c.getTopN(), weights(c), c.getTimeWindowDays(), c.getDiversity(), c.getFreshness(), c.getMinScore(),
                c.getExcludeSeenDays(), c.getUpdatedBy(), c.getUpdatedAt(), r.model(), r.version(), r.reason());
    }

    private String snapshot(RecommendationConfig c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("mode", c.getMode());
        m.put("model", c.getModelName());
        m.put("version", c.getModelVersion());
        m.put("default", c.getDefaultModel());
        m.put("topN", c.getTopN());
        m.put("weights", weights(c));
        m.put("timeWindowDays", c.getTimeWindowDays());
        m.put("diversity", c.getDiversity());
        m.put("freshness", c.getFreshness());
        m.put("minScore", c.getMinScore());
        m.put("excludeSeenDays", c.getExcludeSeenDays());
        Resolution r = resolve(c);
        m.put("effectiveModel", r.model());
        m.put("effectiveVersion", r.version());
        return write(m);
    }

    private String write(Object o) {
        try {
            return mapper.writeValueAsString(o);
        } catch (Exception e) {
            return String.valueOf(o);
        }
    }
}
