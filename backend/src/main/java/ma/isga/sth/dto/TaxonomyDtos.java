package ma.isga.sth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class TaxonomyDtos {
    private TaxonomyDtos() {}

    public record CategoryDto(Long id, String name, String slug, String description, long resourceCount) {}

    public record TechnologyDto(Long id, String name, String slug) {}

    public record NamedRequest(@NotBlank @Size(max = 100) String name, String description) {}

    public record SourceDto(Long id, String name, String kind, String connector, String baseUrl, boolean enabled,
                            String syncQuery, int syncIntervalH, int dailyQuota, boolean autoApprove,
                            Instant lastSyncAt, String termsUrl) {}

    public record SourceUpsert(@NotBlank String name, @NotBlank String kind, String connector, String baseUrl,
                               boolean enabled, String syncQuery, Integer syncIntervalH, Integer dailyQuota,
                               boolean autoApprove, String termsUrl) {}

    public record Taxonomy(java.util.List<CategoryDto> categories, java.util.List<TechnologyDto> technologies,
                           java.util.List<String> types, java.util.List<String> levels,
                           java.util.List<String> languages, java.util.List<String> sources) {}

    /** Sous-domaine avec ses listes indicatives et le nombre de ressources actives par type. */
    public record SubdomainDto(Long id, String name, String slug, String description, java.util.List<String> languages,
                               java.util.List<String> frameworks, java.util.List<String> tools,
                               java.util.List<String> careers, String levelHint, long resourceCount,
                               java.util.Map<String, Long> typeCounts) {}

    public record DomainDto(Long id, String name, String slug, String description, String kind, long resourceCount,
                            java.util.List<SubdomainDto> subdomains) {}

    public record SubdomainRef(String name, String slug) {}

    public record CareerDto(Long id, String name, String slug, String domain, String domainSlug, String area,
                            String mission, String skills, java.util.List<String> technologies,
                            java.util.List<SubdomainRef> subdomains, String levelHint) {}

    public record LevelGuide(String level, String expectations, String deliverables, String howToProgress) {}

    public record GuideNote(String topic, String note) {}

    public record Guide(java.util.List<LevelGuide> levels, java.util.List<GuideNote> notes) {}
}
