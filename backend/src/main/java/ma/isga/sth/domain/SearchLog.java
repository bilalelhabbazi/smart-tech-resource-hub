package ma.isga.sth.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "searches")
@Getter @Setter @NoArgsConstructor
public class SearchLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id")
    private Long userId;

    @Column(name = "session_id")
    private String sessionId;

    private String query;
    private String filters;

    @Column(name = "results_count")
    private Integer resultsCount;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();
}
