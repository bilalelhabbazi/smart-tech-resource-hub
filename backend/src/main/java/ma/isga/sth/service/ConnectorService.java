package ma.isga.sth.service;

import ma.isga.sth.connector.Connector;
import ma.isga.sth.domain.Enums;
import ma.isga.sth.domain.Source;
import ma.isga.sth.dto.ResourceDtos.ImportReport;
import ma.isga.sth.dto.ResourceDtos.ResourceUpsert;
import ma.isga.sth.repo.SourceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Synchronisation des sources API selon leur fréquence et leur quota (§2 Contrôle des imports). */
@Service
public class ConnectorService {
    private static final Logger log = LoggerFactory.getLogger(ConnectorService.class);
    private final Map<String, Connector> connectors;
    private final SourceRepository sources;
    private final ImportService importService;

    public ConnectorService(List<Connector> connectors, SourceRepository sources, ImportService importService) {
        this.connectors = connectors.stream().collect(Collectors.toMap(Connector::key, Function.identity()));
        this.sources = sources;
        this.importService = importService;
    }

    public List<String> available() {
        return connectors.keySet().stream().sorted().toList();
    }

    public ImportReport sync(Long sourceId, boolean dryRun, String triggeredBy) {
        Source s = sources.findById(sourceId).orElseThrow(() -> ApiException.notFound("Source"));
        if (s.getConnector() == null || !connectors.containsKey(s.getConnector())) {
            throw ApiException.badRequest("Aucun connecteur pour la source " + s.getName());
        }
        List<ResourceUpsert> items;
        try {
            items = connectors.get(s.getConnector()).fetch(s, Math.min(s.getDailyQuota(), 100));
        } catch (Exception e) {
            // Le job est tout de même journalisé pour le suivi des erreurs d'import
            var job = importService.recordFailure(s, Enums.JobKind.API_SYNC, e.getMessage(), triggeredBy);
            throw ApiException.badRequest("Échec de la synchronisation " + s.getName() + " (job #" + job.getId() + ") : " + e.getMessage());
        }
        ImportReport r = importService.ingest(items, s, Enums.JobKind.API_SYNC, dryRun, s.isAutoApprove(), triggeredBy);
        if (!dryRun) {
            s.setLastSyncAt(Instant.now());
            sources.save(s);
        }
        return r;
    }

    /** Planification : chaque heure, synchronise les sources API activées dont l'intervalle est écoulé. */
    @Scheduled(cron = "0 15 * * * *")
    public void scheduledSync() {
        for (Source s : sources.findByKindAndEnabledTrue("API")) {
            if (s.getLastSyncAt() != null && s.getLastSyncAt().isAfter(Instant.now().minus(s.getSyncIntervalH(), ChronoUnit.HOURS))) continue;
            try {
                ImportReport r = sync(s.getId(), false, "scheduler");
                log.info("Sync {} : {} trouvées, {} créées, {} maj, {} doublons", s.getName(), r.found(), r.created(), r.updated(), r.duplicates());
            } catch (Exception e) {
                log.warn("Sync {} en échec : {}", s.getName(), e.getMessage());
            }
        }
    }
}
