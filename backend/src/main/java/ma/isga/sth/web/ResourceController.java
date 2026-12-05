package ma.isga.sth.web;

import jakarta.validation.Valid;
import ma.isga.sth.domain.Enums;
import ma.isga.sth.dto.ResourceDtos.*;
import ma.isga.sth.security.CurrentUser;
import ma.isga.sth.service.ApiException;
import ma.isga.sth.service.InteractionService;
import ma.isga.sth.service.ResourceService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.Map;

/** Catalogue public : recherche plein texte, filtres, fiche ressource, avis. */
@RestController
@RequestMapping("/api/resources")
public class ResourceController {
    private final ResourceService resources;
    private final InteractionService interactions;

    public ResourceController(ResourceService resources, InteractionService interactions) {
        this.resources = resources;
        this.interactions = interactions;
    }

    @GetMapping
    public PageResponse<ResourceCard> search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Enums.ResourceType type,
            @RequestParam(required = false) String technology,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String domain,
            @RequestParam(required = false) Enums.Level level,
            @RequestParam(required = false) String language,
            @RequestParam(required = false) Integer maxDuration,
            @RequestParam(required = false) String source,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate publishedAfter,
            @RequestParam(required = false) String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestHeader(value = "X-Session-Id", required = false) String sessionId) {
        var query = new SearchQuery(q, type, technology, category, level, language, maxDuration, source, publishedAfter, sort, domain);
        return resources.search(query, page, size, sessionId, false, null);
    }

    @GetMapping("/{id}")
    public ResourceDetail detail(@PathVariable Long id) {
        ResourceDetail d = resources.detail(id);
        boolean admin = CurrentUser.get().map(u -> u.isAdmin()).orElse(false);
        if (d.status() != Enums.ResourceStatus.ACTIVE && !admin) throw ApiException.notFound("Ressource");
        return d;
    }

    /** État utilisateur sur la fiche (favori, note, progression) — authentifié. */
    @GetMapping("/{id}/me")
    public UserResourceState myState(@PathVariable Long id) {
        return resources.userState(CurrentUser.require().id(), id);
    }

    @GetMapping("/{id}/ratings")
    public PageResponse<RatingDto> ratings(@PathVariable Long id, @RequestParam(defaultValue = "0") int page,
                                           @RequestParam(defaultValue = "10") int size) {
        return interactions.ratingsFor(id, page, size);
    }

    @PutMapping("/{id}/rating")
    public RatingDto rate(@PathVariable Long id, @Valid @RequestBody RatingRequest req) {
        return interactions.rate(CurrentUser.require().id(), id, req);
    }

    @PutMapping("/{id}/favorite")
    public Map<String, Boolean> favorite(@PathVariable Long id) {
        return Map.of("favorite", interactions.addFavorite(CurrentUser.require().id(), id));
    }

    @DeleteMapping("/{id}/favorite")
    public Map<String, Boolean> unfavorite(@PathVariable Long id) {
        return Map.of("favorite", interactions.removeFavorite(CurrentUser.require().id(), id));
    }

    @PutMapping("/{id}/progress")
    public ProgressDto progress(@PathVariable Long id, @Valid @RequestBody ProgressRequest req) {
        return interactions.updateProgress(CurrentUser.require().id(), id, req);
    }

    @DeleteMapping("/{id}/progress")
    public void removeProgress(@PathVariable Long id) {
        interactions.removeProgress(CurrentUser.require().id(), id);
    }
}
