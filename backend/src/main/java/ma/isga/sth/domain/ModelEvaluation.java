package ma.isga.sth.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "model_evaluations")
@Getter @Setter @NoArgsConstructor
public class ModelEvaluation {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "model_version_id", nullable = false)
    private Long modelVersionId;

    private int k;

    @Column(name = "precision_at_k") private Double precisionAtK;
    @Column(name = "recall_at_k") private Double recallAtK;
    @Column(name = "ndcg_at_k") private Double ndcgAtK;
    @Column(name = "map_at_k") private Double mapAtK;
    private Double mrr;
    private Double coverage;
    private Double diversity;
    private Double novelty;

    @Column(name = "n_eval_users")
    private Integer nEvalUsers;

    @Column(name = "split_at")
    private Instant splitAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();
}
