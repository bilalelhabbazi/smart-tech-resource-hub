package ma.isga.sth.service;

import ma.isga.sth.config.AppProperties;
import ma.isga.sth.repo.UserEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/** Politique de conservation des interactions (§12 Data Governance). */
@Component
public class MaintenanceJobs {
    private static final Logger log = LoggerFactory.getLogger(MaintenanceJobs.class);
    private final UserEventRepository events;
    private final AppProperties props;

    public MaintenanceJobs(UserEventRepository events, AppProperties props) {
        this.events = events;
        this.props = props;
    }

    @Scheduled(cron = "0 0 4 * * *")
    @Transactional
    public void purgeOldEvents() {
        int n = events.deleteOlderThan(Instant.now().minus(props.privacy().eventRetentionDays(), ChronoUnit.DAYS));
        if (n > 0) log.info("Rétention : {} événement(s) supprimé(s)", n);
    }
}
