package ma.isga.sth.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/** Trace d'une liste de recommandations affichée (modèle/version, date, liste ordonnée). */
@Entity
@Table(name = "recommendation_impressions")
@Getter @Setter @NoArgsConstructor
public class RecommendationImpression {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "request_id", nullable = false, unique = true)
    private UUID requestId;

    @Column(name = "user_id")
    private Long userId;

    @Column(name = "session_id")
    private String sessionId;

    @Column(nullable = false)
    private String slot;

    @Column(nullable = false)
    private String mode;

    @Column(name = "model_name", nullable = false)
    private String modelName;

    @Column(name = "model_version")
    private String modelVersion;

    private boolean fallback;

    @Column(name = "resource_ids", nullable = false)
    private String resourceIds;

    @Column(name = "latency_ms")
    private Integer latencyMs;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();
}
