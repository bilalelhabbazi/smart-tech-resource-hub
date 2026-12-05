package ma.isga.sth.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "resource_progress")
@Getter @Setter @NoArgsConstructor
public class ResourceProgress {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "resource_id")
    private Resource resource;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Enums.ProgressStatus status = Enums.ProgressStatus.IN_PROGRESS;

    @Column(nullable = false)
    private short percent;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();
}
