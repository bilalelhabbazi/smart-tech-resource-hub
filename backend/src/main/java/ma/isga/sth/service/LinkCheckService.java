package ma.isga.sth.service;

import ma.isga.sth.domain.Enums;
import ma.isga.sth.domain.IngestionJob;
import ma.isga.sth.domain.Resource;
import ma.isga.sth.repo.IngestionJobRepository;
import ma.isga.sth.repo.ResourceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Détection des liens cassés. Seuls les codes 404/410 rendent une ressource « indisponible » ;
 * les autres erreurs (403, 405, 429, 5xx, timeout) sont considérées comme non concluantes.
 */
@Service
public class LinkCheckService {
    private static final Logger log = LoggerFactory.getLogger(LinkCheckService.class);
    private final ResourceRepository resources;
    private final IngestionJobRepository jobs;
    private final TransactionTemplate tx;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NORMAL).build();

    public LinkCheckService(ResourceRepository resources, IngestionJobRepository jobs, TransactionTemplate tx) {
        this.resources = resources;
        this.jobs = jobs;
        this.tx = tx;
    }

    @CacheEvict(cacheNames = ma.isga.sth.config.CacheConfig.RESOURCE, allEntries = true)
    public IngestionJob run(int batch, String triggeredBy) {
        IngestionJob job = new IngestionJob();
        job.setKind(Enums.JobKind.LINK_CHECK);
        job.setTriggeredBy(triggeredBy);
        jobs.save(job);
        List<Resource> toCheck = resources.findToCheck(Enums.ResourceStatus.ACTIVE,
                Instant.now().minus(7, ChronoUnit.DAYS), PageRequest.of(0, batch));
        job.setItemsFound(toCheck.size());
        int broken = 0, ok = 0, inconclusive = 0;
        for (Resource r : toCheck) {
            int code = status(r.openUrl());
            final boolean dead = code == 404 || code == 410;
            if (dead) {
                broken++;
                job.appendLog("Lien cassé (" + code + ") : #" + r.getId() + " " + r.openUrl());
            } else if (code >= 200 && code < 400) ok++;
            else {
                inconclusive++;
                job.appendLog("Non concluant (" + code + ") : #" + r.getId());
            }
            tx.executeWithoutResult(s -> resources.findById(r.getId()).ifPresent(x -> {
                x.setLastCheckedAt(Instant.now());
                if (dead) x.setStatus(Enums.ResourceStatus.UNAVAILABLE);
            }));
        }
        job.setItemsUpdated(broken);
        job.setItemsCreated(0);
        job.setItemsFailed(inconclusive);
        job.setStatus(Enums.JobStatus.SUCCESS);
        job.setFinishedAt(Instant.now());
        job.appendLog("OK=" + ok + " cassés=" + broken + " non concluants=" + inconclusive);
        jobs.save(job);
        log.info("Vérification des liens : {} OK, {} cassés, {} non concluants", ok, broken, inconclusive);
        return job;
    }

    @Scheduled(cron = "0 30 3 * * *")
    public void nightly() {
        run(200, "scheduler");
    }

    private int status(String url) {
        try {
            HttpRequest head = HttpRequest.newBuilder(URI.create(url)).method("HEAD", HttpRequest.BodyPublishers.noBody())
                    .timeout(Duration.ofSeconds(10)).header("User-Agent", "SmartTechResourceHub-LinkChecker/1.0").build();
            int code = http.send(head, HttpResponse.BodyHandlers.discarding()).statusCode();
            if (code == 405 || code == 403) {
                HttpRequest get = HttpRequest.newBuilder(URI.create(url)).GET().timeout(Duration.ofSeconds(10))
                        .header("User-Agent", "SmartTechResourceHub-LinkChecker/1.0").build();
                code = http.send(get, HttpResponse.BodyHandlers.discarding()).statusCode();
            }
            return code;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return -1;
        } catch (Exception e) {
            return -1;
        }
    }
}
