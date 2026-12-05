package ma.isga.sth.service;

import ma.isga.sth.config.CacheConfig;
import ma.isga.sth.dto.RecoDtos.MlRecommendRequest;
import ma.isga.sth.dto.RecoDtos.MlRecommendResponse;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

/** Client HTTP du microservice ML (FastAPI). */
@Component
public class MlClient {
    private final RestClient client;
    private final RestClient trainingClient;

    public MlClient(RestClient mlRestClient, RestClient mlTrainingRestClient) {
        this.client = mlRestClient;
        this.trainingClient = mlTrainingRestClient;
    }

    public MlRecommendResponse recommend(MlRecommendRequest req) {
        return client.post().uri("/recommend").contentType(MediaType.APPLICATION_JSON).body(req)
                .retrieve().body(MlRecommendResponse.class);
    }

    /** Listes non personnalisées (populaires, tendances, par technologie) : mises en cache Redis 5 min. */
    @Cacheable(cacheNames = CacheConfig.RECO_GLOBAL,
            key = "#req.slot() + ':' + #req.model() + ':' + #req.version() + ':' + #req.technology() + ':' + #req.topN() + ':' + #req.params()",
            unless = "#result == null || #result.items().isEmpty()")
    public MlRecommendResponse recommendGlobal(MlRecommendRequest req) {
        return recommend(req);
    }

    public Map<String, Object> train(List<String> models, boolean autoApprove) {
        return trainingClient.post().uri("/train").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("models", models == null ? List.of() : models, "auto_approve", autoApprove))
                .retrieve().body(new ParameterizedTypeReference<Map<String, Object>>() {});
    }

    public Map<String, Object> health() {
        return client.get().uri("/health").retrieve().body(new ParameterizedTypeReference<Map<String, Object>>() {});
    }
}
