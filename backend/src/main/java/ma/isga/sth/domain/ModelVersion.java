package ma.isga.sth.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** Version de modèle enregistrée par le service ML (registre partagé avec MLflow). */
@Entity
@Table(name = "model_versions")
@Getter @Setter @NoArgsConstructor
public class ModelVersion {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "model_name", nullable = false)
    private String modelName;

    @Column(nullable = false)
    private String version;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Enums.ModelStatus status = Enums.ModelStatus.CANDIDATE;

    @Column(name = "is_default")
    private boolean isDefault;

    @Column(name = "trained_at", nullable = false)
    private Instant trainedAt = Instant.now();

    private String params;
    private String metrics;

    @Column(name = "mlflow_run_id")
    private String mlflowRunId;

    @Column(name = "artifact_path")
    private String artifactPath;

    @Column(name = "data_snapshot")
    private String dataSnapshot;

    @Column(name = "n_users")
    private Integer nUsers;

    @Column(name = "n_items")
    private Integer nItems;

    @Column(name = "n_interactions")
    private Integer nInteractions;

    @Column(name = "passes_gate")
    private boolean passesGate;

    @Column(name = "validated_by")
    private String validatedBy;

    @Column(name = "validated_at")
    private Instant validatedAt;

    private String notes;
}
