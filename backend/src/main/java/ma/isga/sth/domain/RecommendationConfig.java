package ma.isga.sth.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** Configuration du moteur par type de liste (slot). */
@Entity
@Table(name = "recommendation_configs")
@Getter @Setter @NoArgsConstructor
public class RecommendationConfig {
    @Id
    @Enumerated(EnumType.STRING)
    private Enums.RecoSlot slot;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Enums.RecoMode mode = Enums.RecoMode.DEFAULT;

    /** Modèle choisi en mode MANUEL. */
    @Column(name = "model_name", nullable = false)
    private String modelName;

    /** Version épinglée (null = dernière version validée). */
    @Column(name = "model_version")
    private String modelVersion;

    /** Modèle stable de référence, utilisé en mode DEFAULT et comme repli. */
    @Column(name = "default_model", nullable = false)
    private String defaultModel;

    @Column(name = "top_n", nullable = false)
    private int topN = 12;

    /** Poids JSON des signaux pour le modèle hybride. */
    private String weights;

    @Column(name = "time_window_days", nullable = false)
    private int timeWindowDays = 30;

    @Column(nullable = false)
    private double diversity = 0.3;

    @Column(nullable = false)
    private double freshness = 0.1;

    @Column(name = "min_score", nullable = false)
    private double minScore = 0.0;

    @Column(name = "exclude_seen_days", nullable = false)
    private int excludeSeenDays = 7;

    @Column(name = "updated_by")
    private String updatedBy;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();
}
