package ma.isga.sth.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "recommendation_clicks")
@Getter @Setter @NoArgsConstructor
public class RecommendationClick {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "request_id", nullable = false)
    private UUID requestId;

    @Column(name = "user_id")
    private Long userId;

    @Column(name = "resource_id", nullable = false)
    private Long resourceId;

    private Integer position;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();
}
