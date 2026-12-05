package ma.isga.sth.service;

import ma.isga.sth.config.CacheConfig;
import ma.isga.sth.domain.*;
import ma.isga.sth.dto.ResourceDtos.*;
import ma.isga.sth.repo.*;
import ma.isga.sth.security.CurrentUser;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ResourceService {
    private final ResourceRepository resources;
    private final RatingRepository ratings;
    private final FavoriteRepository favorites;
    private final ResourceProgressRepository progress;
    private final SearchLogRepository searches;
    private final TaxonomyService taxonomy;
    private final AuditService audit;
    private final EventService events;

    public ResourceService(ResourceRepository resources, RatingRepository ratings, FavoriteRepository favorites,
                           ResourceProgressRepository progress, SearchLogRepository searches, TaxonomyService taxonomy,
                           AuditService audit, EventService events) {
        this.resources = resources;
        this.ratings = ratings;
        this.favorites = favorites;
        this.progress = progress;
        this.searches = searches;
        this.taxonomy = taxonomy;
        this.audit = audit;
        this.events = events;
    }

    // ---------------------------------------------------------------- lecture publique
    @Transactional
    public PageResponse<ResourceCard> search(SearchQuery q, int page, int size, String sessionId, boolean adminView,
                                             Enums.ResourceStatus statusFilter) {
        Sort sort = switch (q.sort() == null ? "" : q.sort()) {
            case "newest" -> Sort.by(Sort.Order.desc("collectedAt"));
            case "title" -> Sort.by("title");
            case "duration" -> Sort.by(Sort.Order.asc("estimatedDuration"));
            default -> Sort.by(Sort.Order.desc("updatedAt"));
        };
        Enums.ResourceStatus status = adminView ? statusFilter : Enums.ResourceStatus.ACTIVE;
        Page<Resource> p = resources.findAll(ResourceSpecifications.search(q, status),
                PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 100), sort));
        hydrate(p.getContent());

        if (!adminView && (q.q() != null && !q.q().isBlank() || q.technology() != null || q.type() != null)) {
            SearchLog log = new SearchLog();
            log.setUserId(CurrentUser.id().orElse(null));
            log.setSessionId(sessionId);
            log.setQuery(q.q() == null ? null : q.q().trim().substring(0, Math.min(300, q.q().trim().length())));
            log.setFilters(filtersOf(q));
            log.setResultsCount((int) p.getTotalElements());
            searches.save(log);
            events.recordServerEvent(Enums.EventType.SEARCH, null, sessionId, null, q.q());
        }
        return new PageResponse<>(p.getContent().stream().map(ResourceMapper::toCard).toList(),
                p.getNumber(), p.getSize(), p.getTotalElements(), p.getTotalPages());
    }

    @Cacheable(cacheNames = CacheConfig.RESOURCE, key = "#id")
    @Transactional(readOnly = true)
    public ResourceDetail detail(Long id) {
        Resource r = resources.findDetailedById(id).orElseThrow(() -> ApiException.notFound("Ressource"));
        return ResourceMapper.toDetail(r, ratings.averageForResource(id), ratings.countByResourceId(id),
                favorites.countByResourceId(id));
    }

    @Transactional(readOnly = true)
    public UserResourceState userState(Long userId, Long resourceId) {
        boolean fav = favorites.existsByUserIdAndResourceId(userId, resourceId);
        var rating = ratings.findByUserIdAndResourceId(userId, resourceId);
        var prog = progress.findByUserIdAndResourceId(userId, resourceId);
        return new UserResourceState(fav, rating.map(r -> (int) r.getScore()).orElse(null),
                rating.map(Rating::getComment).orElse(null),
                prog.map(ResourceProgress::getStatus).orElse(null), prog.map(x -> (int) x.getPercent()).orElse(null));
    }

    /** Charge des cartes dans l'ordre des identifiants donnés (utilisé par le moteur de recommandation). */
    @Transactional(readOnly = true)
    public List<ResourceCard> cardsInOrder(List<Long> ids) {
        if (ids.isEmpty()) return List.of();
        Map<Long, Resource> byId = resources.findAllDetailedByIdIn(ids).stream()
                .filter(r -> r.getStatus() == Enums.ResourceStatus.ACTIVE)
                .collect(Collectors.toMap(Resource::getId, Function.identity()));
        return ids.stream().map(byId::get).filter(Objects::nonNull).map(ResourceMapper::toCard).toList();
    }

    // ---------------------------------------------------------------- administration
    @Transactional
    public ResourceDetail create(ResourceUpsert req) {
        String url = Slugs.canonicalUrl(req.canonicalUrl());
        resources.findByCanonicalUrl(url).ifPresent(r -> {
            throw ApiException.conflict("Doublon : cette URL existe déjà (ressource #" + r.getId() + ")");
        });
        Resource r = new Resource();
        apply(r, req, url, req.canonicalUrl());
        if (req.status() == null) r.setStatus(Enums.ResourceStatus.ACTIVE);
        validateForActivation(r);
        resources.save(r);
        audit.log("RESOURCE_CREATE", "resource:" + r.getId(), r.getTitle());
        return toDetailNoCache(r);
    }

    @Caching(evict = {@CacheEvict(cacheNames = CacheConfig.RESOURCE, key = "#id"),
            @CacheEvict(cacheNames = CacheConfig.TAXONOMY, allEntries = true)})
    @Transactional
    public ResourceDetail update(Long id, ResourceUpsert req) {
        Resource r = resources.findDetailedById(id).orElseThrow(() -> ApiException.notFound("Ressource"));
        String url = Slugs.canonicalUrl(req.canonicalUrl());
        resources.findByCanonicalUrl(url).filter(o -> !o.getId().equals(id)).ifPresent(o -> {
            throw ApiException.conflict("Doublon : URL déjà utilisée par la ressource #" + o.getId());
        });
        apply(r, req, url, req.canonicalUrl());
        validateForActivation(r);
        audit.log("RESOURCE_UPDATE", "resource:" + id, r.getTitle());
        return toDetailNoCache(r);
    }

    @Caching(evict = {@CacheEvict(cacheNames = CacheConfig.RESOURCE, key = "#id"),
            @CacheEvict(cacheNames = CacheConfig.TAXONOMY, allEntries = true)})
    @Transactional
    public ResourceDetail changeStatus(Long id, StatusUpdate req) {
        Resource r = resources.findDetailedById(id).orElseThrow(() -> ApiException.notFound("Ressource"));
        Enums.ResourceStatus old = r.getStatus();
        r.setStatus(req.status());
        validateForActivation(r);
        audit.log("RESOURCE_STATUS", "resource:" + id, old + " -> " + req.status() + (req.reason() != null ? " : " + req.reason() : ""));
        return toDetailNoCache(r);
    }

    @Caching(evict = {@CacheEvict(cacheNames = CacheConfig.RESOURCE, key = "#id"),
            @CacheEvict(cacheNames = CacheConfig.TAXONOMY, allEntries = true)})
    @Transactional
    public void delete(Long id) {
        Resource r = resources.findById(id).orElseThrow(() -> ApiException.notFound("Ressource"));
        resources.delete(r);
        audit.log("RESOURCE_DELETE", "resource:" + id, r.getTitle());
    }

    /**
     * Critère de validation (§8) : une ressource active doit avoir une URL source, une provenance,
     * un type et un statut de licence connu ou explicitement « à vérifier ».
     */
    static void validateForActivation(Resource r) {
        if (r.getStatus() != Enums.ResourceStatus.ACTIVE) return;
        List<String> missing = new ArrayList<>();
        if (r.getCanonicalUrl() == null) missing.add("URL source");
        if (r.getSource() == null) missing.add("source / provenance");
        if (r.getResourceType() == null) missing.add("type");
        if (r.getLicenseStatus() == null) missing.add("statut de licence");
        if (!missing.isEmpty()) {
            throw ApiException.badRequest("Activation impossible, champs manquants : " + String.join(", ", missing));
        }
    }

    /**
     * @param canonicalUrl URL normalisée (détection des doublons uniquement)
     * @param sourceUrl    URL exacte fournie : c'est elle qu'ouvre l'utilisateur (« Ouvrir la source »)
     */
    void apply(Resource r, ResourceUpsert req, String canonicalUrl, String sourceUrl) {
        r.setTitle(req.title().trim());
        r.setSourceUrl(sourceUrl == null || sourceUrl.isBlank() ? canonicalUrl : sourceUrl.trim());
        r.setDescription(req.description());
        r.setCanonicalUrl(canonicalUrl);
        // Vidéo YouTube : lecteur officiel intégré (embed) et miniature déduits de l'URL
        String yt = Slugs.youtubeId(req.embedUrl() != null ? req.embedUrl() : canonicalUrl);
        r.setEmbedUrl(req.embedUrl() != null && !req.embedUrl().isBlank() ? req.embedUrl()
                : (yt != null ? "https://www.youtube.com/embed/" + yt : null));
        r.setThumbnailUrl(req.thumbnailUrl() != null && !req.thumbnailUrl().isBlank() ? req.thumbnailUrl()
                : (yt != null ? "https://i.ytimg.com/vi/" + yt + "/hqdefault.jpg" : null));
        r.setResourceType(req.resourceType());
        r.setCategory(taxonomy.resolveCategory(req.category()));
        r.setLevel(req.level());
        r.setLanguage(req.language() == null ? null : req.language().toLowerCase(Locale.ROOT));
        r.setEstimatedDuration(req.estimatedDuration());
        r.setAuthor(req.author());
        r.setPublisher(req.publisher());
        r.setPublishedAt(req.publishedAt());
        r.setLicense(req.license());
        r.setLicenseStatus(req.licenseStatus() == null ? Enums.LicenseStatus.TO_VERIFY : req.licenseStatus());
        r.setAttribution(req.attribution());
        r.setUsageNotes(req.usageNotes());
        r.setTechnologies(taxonomy.resolveTechnologies(req.technologies()));
        r.setTags(req.tags() == null ? new HashSet<>() : req.tags().stream().filter(t -> t != null && !t.isBlank())
                .map(t -> t.trim().toLowerCase(Locale.ROOT)).limit(30).collect(Collectors.toCollection(HashSet::new)));
        Source src = taxonomy.resolveSource(req.sourceName() == null ? "Manuel" : req.sourceName());
        r.setSource(src);
        r.setExternalId(req.externalId());
        if (req.status() != null) r.setStatus(req.status());
        r.setUpdatedAt(Instant.now());
    }

    private ResourceDetail toDetailNoCache(Resource r) {
        return ResourceMapper.toDetail(r, r.getId() == null ? null : ratings.averageForResource(r.getId()),
                r.getId() == null ? 0 : ratings.countByResourceId(r.getId()),
                r.getId() == null ? 0 : favorites.countByResourceId(r.getId()));
    }

    private static void hydrate(List<Resource> list) {
        list.forEach(r -> {
            r.getTechnologies().size();
            if (r.getCategory() != null) r.getCategory().getName();
            if (r.getSource() != null) r.getSource().getName();
        });
    }

    private static String filtersOf(SearchQuery q) {
        StringJoiner j = new StringJoiner("&");
        if (q.type() != null) j.add("type=" + q.type());
        if (q.technology() != null) j.add("technology=" + q.technology());
        if (q.category() != null) j.add("category=" + q.category());
        if (q.level() != null) j.add("level=" + q.level());
        if (q.language() != null) j.add("language=" + q.language());
        if (q.source() != null) j.add("source=" + q.source());
        if (q.maxDuration() != null) j.add("maxDuration=" + q.maxDuration());
        return j.toString();
    }
}
