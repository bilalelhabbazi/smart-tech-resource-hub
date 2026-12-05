package ma.isga.sth.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "resources")
@Getter @Setter @NoArgsConstructor
public class Resource {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "source_id")
    private Source source;

    @Column(name = "external_id")
    private String externalId;

    @Column(nullable = false)
    private String title;

    private String description;

    @Column(name = "canonical_url", nullable = false, unique = true)
    private String canonicalUrl;

    /** URL d'origine exacte (non normalisée) ouverte par « Ouvrir la source ». */
    @Column(name = "source_url")
    private String sourceUrl;

    /** URL à ouvrir : l'URL d'origine si connue, sinon l'URL canonique. */
    public String openUrl() {
        return sourceUrl != null && !sourceUrl.isBlank() ? sourceUrl : canonicalUrl;
    }

    @Column(name = "embed_url")
    private String embedUrl;

    @Column(name = "thumbnail_url")
    private String thumbnailUrl;

    @Enumerated(EnumType.STRING)
    @Column(name = "resource_type", nullable = false)
    private Enums.ResourceType resourceType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    private Category category;

    @Enumerated(EnumType.STRING)
    private Enums.Level level;

    private String language;

    @Column(name = "estimated_duration")
    private Integer estimatedDuration;

    private String author;
    private String publisher;

    @Column(name = "published_at")
    private LocalDate publishedAt;

    private String license;

    @Enumerated(EnumType.STRING)
    @Column(name = "license_status", nullable = false)
    private Enums.LicenseStatus licenseStatus = Enums.LicenseStatus.TO_VERIFY;

    private String attribution;

    @Column(name = "usage_notes")
    private String usageNotes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Enums.ResourceStatus status = Enums.ResourceStatus.PENDING_REVIEW;

    @Column(name = "collected_at", nullable = false)
    private Instant collectedAt = Instant.now();

    @Column(name = "last_checked_at")
    private Instant lastCheckedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "resource_technologies",
            joinColumns = @JoinColumn(name = "resource_id"),
            inverseJoinColumns = @JoinColumn(name = "technology_id"))
    private Set<Technology> technologies = new HashSet<>();

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "resource_tags", joinColumns = @JoinColumn(name = "resource_id"))
    @Column(name = "tag")
    private Set<String> tags = new HashSet<>();

    @PreUpdate
    void touch() {
        this.updatedAt = Instant.now();
    }
}
