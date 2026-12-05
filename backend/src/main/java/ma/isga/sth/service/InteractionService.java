package ma.isga.sth.service;

import ma.isga.sth.config.CacheConfig;
import ma.isga.sth.domain.*;
import ma.isga.sth.dto.ResourceDtos.*;
import ma.isga.sth.repo.*;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/** Favoris, notes/avis et progression — chaque action génère aussi un événement d'interaction. */
@Service
public class InteractionService {
    private final FavoriteRepository favorites;
    private final RatingRepository ratings;
    private final ResourceProgressRepository progress;
    private final ResourceRepository resources;
    private final UserRepository users;
    private final EventService events;

    public InteractionService(FavoriteRepository favorites, RatingRepository ratings, ResourceProgressRepository progress,
                              ResourceRepository resources, UserRepository users, EventService events) {
        this.favorites = favorites;
        this.ratings = ratings;
        this.progress = progress;
        this.resources = resources;
        this.users = users;
        this.events = events;
    }

    private Resource activeResource(Long id) {
        Resource r = resources.findById(id).orElseThrow(() -> ApiException.notFound("Ressource"));
        if (r.getStatus() != Enums.ResourceStatus.ACTIVE) throw ApiException.badRequest("Ressource non disponible");
        return r;
    }

    @CacheEvict(cacheNames = CacheConfig.RESOURCE, key = "#resourceId")
    @Transactional
    public boolean addFavorite(Long userId, Long resourceId) {
        Resource r = activeResource(resourceId);
        if (favorites.existsByUserIdAndResourceId(userId, resourceId)) return true;
        Favorite f = new Favorite();
        f.setUserId(userId);
        f.setResource(r);
        favorites.save(f);
        events.recordServerEvent(Enums.EventType.FAVORITE, resourceId, null, null, null);
        return true;
    }

    @CacheEvict(cacheNames = CacheConfig.RESOURCE, key = "#resourceId")
    @Transactional
    public boolean removeFavorite(Long userId, Long resourceId) {
        favorites.findByUserIdAndResourceId(userId, resourceId).ifPresent(f -> {
            favorites.delete(f);
            events.recordServerEvent(Enums.EventType.UNFAVORITE, resourceId, null, null, null);
        });
        return false;
    }

    @Transactional(readOnly = true)
    public PageResponse<ResourceCard> listFavorites(Long userId, int page, int size) {
        Page<Favorite> p = favorites.findByUserIdOrderByCreatedAtDesc(userId, PageRequest.of(page, Math.min(size, 100)));
        return new PageResponse<>(p.getContent().stream().map(f -> ResourceMapper.toCard(f.getResource())).toList(),
                p.getNumber(), p.getSize(), p.getTotalElements(), p.getTotalPages());
    }

    @CacheEvict(cacheNames = CacheConfig.RESOURCE, key = "#resourceId")
    @Transactional
    public RatingDto rate(Long userId, Long resourceId, RatingRequest req) {
        activeResource(resourceId);
        Rating r = ratings.findByUserIdAndResourceId(userId, resourceId).orElseGet(() -> {
            Rating n = new Rating();
            n.setUser(users.getReferenceById(userId));
            n.setResourceId(resourceId);
            return n;
        });
        r.setScore((short) req.score());
        r.setComment(req.comment() == null || req.comment().isBlank() ? null : req.comment().trim());
        r.setUpdatedAt(Instant.now());
        ratings.save(r);
        events.recordServerEvent(Enums.EventType.RATING, resourceId, null, (double) req.score(), null);
        return new RatingDto(r.getId(), r.getUser().getDisplayName(), r.getScore(), r.getComment(), r.getUpdatedAt());
    }

    @Transactional(readOnly = true)
    public PageResponse<RatingDto> ratingsFor(Long resourceId, int page, int size) {
        Page<Rating> p = ratings.findByResourceIdOrderByUpdatedAtDesc(resourceId, PageRequest.of(page, Math.min(size, 50)));
        return new PageResponse<>(p.getContent().stream()
                .map(r -> new RatingDto(r.getId(), r.getUser().getDisplayName(), r.getScore(), r.getComment(), r.getUpdatedAt()))
                .toList(), p.getNumber(), p.getSize(), p.getTotalElements(), p.getTotalPages());
    }

    /** Progression déclarée (contenus suivis sur la plateforme). 100 % = terminé. */
    @Transactional
    public ProgressDto updateProgress(Long userId, Long resourceId, ProgressRequest req) {
        Resource r = activeResource(resourceId);
        boolean isNew = progress.findByUserIdAndResourceId(userId, resourceId).isEmpty();
        ResourceProgress p = progress.findByUserIdAndResourceId(userId, resourceId).orElseGet(() -> {
            ResourceProgress n = new ResourceProgress();
            n.setUserId(userId);
            n.setResource(r);
            return n;
        });
        boolean wasCompleted = p.getStatus() == Enums.ProgressStatus.COMPLETED;
        p.setPercent((short) req.percent());
        p.setStatus(req.percent() >= 100 ? Enums.ProgressStatus.COMPLETED : Enums.ProgressStatus.IN_PROGRESS);
        p.setUpdatedAt(Instant.now());
        progress.save(p);
        Enums.EventType type = isNew ? Enums.EventType.PROGRESS_START
                : (p.getStatus() == Enums.ProgressStatus.COMPLETED && !wasCompleted ? Enums.EventType.PROGRESS_COMPLETE
                : Enums.EventType.PROGRESS_UPDATE);
        events.recordServerEvent(type, resourceId, null, (double) req.percent(), null);
        return new ProgressDto(ResourceMapper.toCard(r), p.getStatus(), p.getPercent(), p.getUpdatedAt());
    }

    /**
     * Progression calculée à partir du lecteur vidéo (position la plus avancée / durée).
     * Elle ne recule jamais ; la vidéo est « terminée » à partir de 90 %.
     */
    @Transactional
    public void syncVideoProgress(Long userId, Long resourceId, int percent) {
        Resource r = resources.findById(resourceId).orElse(null);
        if (r == null || r.getStatus() != Enums.ResourceStatus.ACTIVE) return;
        int pct = Math.max(0, Math.min(100, percent >= 90 ? 100 : percent));
        var existing = progress.findByUserIdAndResourceId(userId, resourceId);
        if (existing.isPresent() && existing.get().getPercent() >= pct) return;
        ResourceProgress p = existing.orElseGet(() -> {
            ResourceProgress n = new ResourceProgress();
            n.setUserId(userId);
            n.setResource(r);
            return n;
        });
        boolean wasCompleted = p.getStatus() == Enums.ProgressStatus.COMPLETED;
        p.setPercent((short) pct);
        p.setStatus(pct >= 100 ? Enums.ProgressStatus.COMPLETED : Enums.ProgressStatus.IN_PROGRESS);
        p.setUpdatedAt(Instant.now());
        progress.save(p);
        if (existing.isEmpty()) events.recordServerEvent(Enums.EventType.PROGRESS_START, resourceId, null, (double) pct, "video");
        if (pct >= 100 && !wasCompleted) events.recordServerEvent(Enums.EventType.PROGRESS_COMPLETE, resourceId, null, 100.0, "video");
    }

    @Transactional
    public void removeProgress(Long userId, Long resourceId) {
        progress.findByUserIdAndResourceId(userId, resourceId).ifPresent(progress::delete);
    }

    @Transactional(readOnly = true)
    public List<ProgressDto> listProgress(Long userId) {
        return progress.findByUserIdOrderByUpdatedAtDesc(userId).stream()
                .map(p -> new ProgressDto(ResourceMapper.toCard(p.getResource()), p.getStatus(), p.getPercent(), p.getUpdatedAt()))
                .toList();
    }
}
