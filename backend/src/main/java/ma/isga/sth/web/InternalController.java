package ma.isga.sth.web;

import ma.isga.sth.service.LinkCheckService;
import ma.isga.sth.service.RecommendationConfigService;
import org.springframework.cache.CacheManager;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** Endpoints service-à-service (Prefect, service ML) protégés par X-Internal-Token. */
@RestController
@RequestMapping("/api/internal")
public class InternalController {
    private final RecommendationConfigService configs;
    private final LinkCheckService linkCheck;
    private final CacheManager caches;

    public InternalController(RecommendationConfigService configs, LinkCheckService linkCheck, CacheManager caches) {
        this.configs = configs;
        this.linkCheck = linkCheck;
        this.caches = caches;
    }

    @GetMapping("/data-stats")
    public Map<String, Object> dataStats() {
        long[] s = configs.dataStats();
        return Map.of("interactions", s[0], "users", s[1], "collaborativeReady", configs.collaborativeDataSufficient());
    }

    /** Appelé après un entraînement : invalide les listes en cache. */
    @PostMapping("/models/refreshed")
    public Map<String, String> modelsRefreshed() {
        var c = caches.getCache(ma.isga.sth.config.CacheConfig.RECO_GLOBAL);
        if (c != null) c.clear();
        return Map.of("status", "ok");
    }

    @PostMapping("/link-check")
    public Map<String, Object> linkCheck(@RequestParam(defaultValue = "100") int batch) {
        var job = linkCheck.run(Math.min(batch, 500), "orchestrator");
        return Map.of("jobId", job.getId(), "checked", job.getItemsFound(), "broken", job.getItemsUpdated());
    }
}
