package ma.isga.sth.web.admin;

import jakarta.validation.Valid;
import ma.isga.sth.domain.Enums.RecoSlot;
import ma.isga.sth.dto.RecoDtos.*;
import ma.isga.sth.service.ModelRegistryService;
import ma.isga.sth.service.RecommendationConfigService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Configuration du moteur (§5.3) et registre des modèles (§6). */
@RestController
@RequestMapping("/api/admin")
public class AdminRecommendationController {
    private final RecommendationConfigService configs;
    private final ModelRegistryService models;

    public AdminRecommendationController(RecommendationConfigService configs, ModelRegistryService models) {
        this.configs = configs;
        this.models = models;
    }

    @GetMapping("/recommendation-config")
    public List<ConfigDto> config() {
        return configs.list();
    }

    @PutMapping("/recommendation-config/{slot}")
    public ConfigDto update(@PathVariable RecoSlot slot, @Valid @RequestBody ConfigUpdate req) {
        return configs.update(slot, req);
    }

    @GetMapping("/recommendation-config/history")
    public List<ConfigHistoryDto> history(@RequestParam(required = false) String slot,
                                          @RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "50") int size) {
        return configs.history(slot, page, size);
    }

    @GetMapping("/models")
    public List<ModelDto> models() {
        return models.list();
    }

    @GetMapping("/models/catalog")
    public Map<String, Object> catalog() {
        long[] stats = configs.dataStats();
        return Map.of("models", models.catalog(), "interactions", stats[0], "users", stats[1],
                "collaborativeReady", configs.collaborativeDataSufficient(), "ml", models.mlHealth());
    }

    @PatchMapping("/models/{id}/status")
    public ModelDto decide(@PathVariable Long id, @Valid @RequestBody ModelDecision d) {
        return models.decide(id, d);
    }

    @PostMapping("/models/{id}/default")
    public ModelDto setDefault(@PathVariable Long id) {
        return models.setDefault(id);
    }

    @PostMapping("/models/train")
    public Map<String, Object> train(@RequestBody(required = false) TrainRequest req) {
        return models.train(req == null ? new TrainRequest(null, false) : req);
    }
}
