package ma.isga.sth.dto;

import jakarta.validation.constraints.*;
import ma.isga.sth.domain.Enums;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class RecoDtos {
    private RecoDtos() {}

    public record RecommendedItem(ResourceDtos.ResourceCard resource, double score, String reason, int position) {}

    /** Liste traçable : requestId à renvoyer avec les clics. */
    public record RecommendationResponse(
            UUID requestId, Enums.RecoSlot slot, Enums.RecoMode mode, String model, String modelVersion,
            boolean fallback, List<RecommendedItem> items) {}

    // ---- contrat avec le service ML (FastAPI)
    public record MlRecommendRequest(
            Long userId, String slot, String model, String version, int topN, Long resourceId, String technology,
            List<Long> excludeIds, Map<String, Object> params) {}

    public record MlItem(Long resourceId, double score, String reason) {}

    public record MlRecommendResponse(String model, String version, List<MlItem> items) {}

    // ---- configuration administrateur
    public record ConfigDto(
            Enums.RecoSlot slot, Enums.RecoMode mode, String modelName, String modelVersion, String defaultModel,
            int topN, Map<String, Double> weights, int timeWindowDays, double diversity, double freshness,
            double minScore, int excludeSeenDays, String updatedBy, Instant updatedAt,
            String effectiveModel, String effectiveVersion, String effectiveReason) {}

    public record ConfigUpdate(
            @NotNull Enums.RecoMode mode,
            @NotBlank String modelName,
            String modelVersion,
            @NotBlank String defaultModel,
            @Min(1) @Max(100) int topN,
            Map<String, Double> weights,
            @Min(1) @Max(365) int timeWindowDays,
            @DecimalMin("0.0") @DecimalMax("1.0") double diversity,
            @DecimalMin("0.0") @DecimalMax("1.0") double freshness,
            @DecimalMin("0.0") double minScore,
            @Min(0) @Max(365) int excludeSeenDays,
            @NotBlank @Size(max = 500) String reason) {}

    public record ConfigHistoryDto(Long id, String slot, String changedBy, Instant changedAt,
                                   String oldConfig, String newConfig, String reason) {}

    public record EvaluationDto(int k, Double precision, Double recall, Double ndcg, Double map, Double mrr,
                                Double coverage, Double diversity, Double novelty, Integer nEvalUsers, Instant splitAt) {}

    public record ModelDto(Long id, String modelName, String version, Enums.ModelStatus status, boolean isDefault,
                           Instant trainedAt, String params, String metrics, String mlflowRunId,
                           Integer nUsers, Integer nItems, Integer nInteractions, boolean passesGate,
                           String validatedBy, Instant validatedAt, String notes, List<EvaluationDto> evaluations) {}

    public record ModelDecision(@NotNull Enums.ModelStatus status, @Size(max = 1000) String notes) {}

    public record TrainRequest(List<String> models, Boolean autoApprove) {}

    /** Modèles disponibles côté moteur, pour l'écran de configuration. */
    public record ModelCatalogEntry(String name, String label, String family, boolean needsTraining,
                                    List<String> slots, boolean dataSufficient) {}
}
