package ma.isga.sth.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "sources")
@Getter @Setter @NoArgsConstructor
public class Source {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String name;

    /** MANUAL ou API. */
    @Column(nullable = false)
    private String kind = "MANUAL";

    /** GITHUB | YOUTUBE | STACKEXCHANGE (null pour les sources manuelles). */
    private String connector;

    @Column(name = "base_url")
    private String baseUrl;

    private boolean enabled = true;

    @Column(name = "sync_query")
    private String syncQuery;

    @Column(name = "sync_interval_h")
    private int syncIntervalH = 24;

    @Column(name = "daily_quota")
    private int dailyQuota = 100;

    @Column(name = "auto_approve")
    private boolean autoApprove;

    @Column(name = "last_sync_at")
    private Instant lastSyncAt;

    @Column(name = "terms_url")
    private String termsUrl;
}
