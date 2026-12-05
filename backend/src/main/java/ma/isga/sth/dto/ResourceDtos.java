package ma.isga.sth.dto;

import jakarta.validation.constraints.*;
import ma.isga.sth.domain.Enums;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

public final class ResourceDtos {
    private ResourceDtos() {}

    /** Carte affichée dans les listes (catalogue, recommandations). */
    public record ResourceCard(
            Long id, String title, String description, String canonicalUrl, String thumbnailUrl,
            Enums.ResourceType resourceType, String category, Enums.Level level, String language,
            Integer estimatedDuration, String publisher, List<String> technologies, String sourceName,
            Enums.LicenseStatus licenseStatus, Enums.ResourceStatus status, String embedUrl) {}

    /** Fiche ressource complète. */
    public record ResourceDetail(
            Long id, String title, String description, String canonicalUrl, String embedUrl, String thumbnailUrl,
            Enums.ResourceType resourceType, String category, Long categoryId, Enums.Level level, String language,
            Integer estimatedDuration, String author, String publisher, LocalDate publishedAt,
            String license, Enums.LicenseStatus licenseStatus, String attribution, String usageNotes,
            List<String> technologies, List<String> tags, String sourceName, String externalId,
            Enums.ResourceStatus status, Instant collectedAt, Instant lastCheckedAt,
            Double averageRating, long ratingsCount, long favoritesCount) {}

    /** Contexte utilisateur sur une fiche (favori, note, progression). */
    public record UserResourceState(boolean favorite, Integer myRating, String myComment,
                                    Enums.ProgressStatus progressStatus, Integer progressPercent) {}

    public record ResourceUpsert(
            @NotBlank @Size(max = 300) String title,
            @Size(max = 10_000) String description,
            @NotBlank @Size(max = 1000) @Pattern(regexp = "^https?://.+", message = "URL http(s) attendue") String canonicalUrl,
            @Size(max = 1000) String embedUrl,
            @Size(max = 1000) String thumbnailUrl,
            @NotNull Enums.ResourceType resourceType,
            String category,
            Enums.Level level,
            @Size(max = 10) String language,
            @PositiveOrZero Integer estimatedDuration,
            @Size(max = 200) String author,
            @Size(max = 200) String publisher,
            LocalDate publishedAt,
            @Size(max = 120) String license,
            Enums.LicenseStatus licenseStatus,
            @Size(max = 500) String attribution,
            String usageNotes,
            Set<String> technologies,
            Set<String> tags,
            String sourceName,
            @Size(max = 200) String externalId,
            Enums.ResourceStatus status) {}

    public record SearchQuery(
            String q, Enums.ResourceType type, String technology, String category, Enums.Level level,
            String language, Integer maxDuration, String source, LocalDate publishedAfter, String sort,
            String domain) {
        public SearchQuery(String q, Enums.ResourceType type, String technology, String category, Enums.Level level,
                           String language, Integer maxDuration, String source, LocalDate publishedAfter, String sort) {
            this(q, type, technology, category, level, language, maxDuration, source, publishedAfter, sort, null);
        }
    }

    public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {}

    public record RatingRequest(@Min(1) @Max(5) int score, @Size(max = 2000) String comment) {}

    public record RatingDto(Long id, String userName, int score, String comment, Instant updatedAt) {}

    public record ProgressRequest(@Min(0) @Max(100) int percent) {}

    public record ProgressDto(ResourceCard resource, Enums.ProgressStatus status, int percent, Instant updatedAt) {}

    public record ImportReport(Long jobId, boolean dryRun, int found, int created, int updated, int duplicates,
                               int failed, List<String> errors) {}

    public record StatusUpdate(@NotNull Enums.ResourceStatus status, String reason) {}
}
