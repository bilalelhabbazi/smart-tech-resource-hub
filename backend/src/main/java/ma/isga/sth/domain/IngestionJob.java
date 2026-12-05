package ma.isga.sth.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "ingestion_jobs")
@Getter @Setter @NoArgsConstructor
public class IngestionJob {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "source_id")
    private Source source;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Enums.JobKind kind;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Enums.JobStatus status = Enums.JobStatus.RUNNING;

    @Column(name = "dry_run")
    private boolean dryRun;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt = Instant.now();

    @Column(name = "finished_at")
    private Instant finishedAt;

    @Column(name = "items_found") private int itemsFound;
    @Column(name = "items_created") private int itemsCreated;
    @Column(name = "items_updated") private int itemsUpdated;
    @Column(name = "items_duplicates") private int itemsDuplicates;
    @Column(name = "items_failed") private int itemsFailed;

    private String log;

    @Column(name = "triggered_by")
    private String triggeredBy;

    public void appendLog(String line) {
        String current = log == null ? "" : log;
        if (current.length() < 20_000) {
            log = current + line + "\n";
        }
    }
}
