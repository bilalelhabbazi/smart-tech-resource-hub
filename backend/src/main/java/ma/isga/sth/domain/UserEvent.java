package ma.isga.sth.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "user_events")
@Getter @Setter @NoArgsConstructor
public class UserEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_id", nullable = false, unique = true)
    private UUID eventId;

    @Column(name = "user_id")
    private Long userId;

    @Column(name = "session_id")
    private String sessionId;

    @Column(name = "resource_id")
    private Long resourceId;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false)
    private Enums.EventType eventType;

    private String slot;

    @Column(name = "request_id")
    private UUID requestId;

    @Column(name = "model_name")
    private String modelName;

    @Column(name = "model_version")
    private String modelVersion;

    private Integer position;

    @Column(name = "dwell_ms")
    private Long dwellMs;

    private Double value;
    private String metadata;
    private boolean synthetic;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();
}
