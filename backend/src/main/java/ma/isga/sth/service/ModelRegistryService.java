package ma.isga.sth.service;

import ma.isga.sth.domain.Enums;
import ma.isga.sth.domain.ModelEvaluation;
import ma.isga.sth.domain.ModelVersion;
import ma.isga.sth.dto.RecoDtos.*;
import ma.isga.sth.repo.ModelEvaluationRepository;
import ma.isga.sth.repo.ModelVersionRepository;
import ma.isga.sth.security.CurrentUser;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Registre des versions de modèles (alimenté par le service ML) et validation humaine. */
@Service
public class ModelRegistryService {
    private final ModelVersionRepository models;
    private final ModelEvaluationRepository evaluations;
    private final MlClient ml;
    private final AuditService audit;
    private final RecommendationConfigService configService;

    public ModelRegistryService(ModelVersionRepository models, ModelEvaluationRepository evaluations, MlClient ml,
                                AuditService audit, RecommendationConfigService configService) {
        this.models = models;
        this.evaluations = evaluations;
        this.ml = ml;
        this.audit = audit;
        this.configService = configService;
    }

    @Transactional(readOnly = true)
    public List<ModelDto> list() {
        return models.findAllByOrderByTrainedAtDesc().stream().map(this::toDto).toList();
    }

    public List<ModelCatalogEntry> catalog() {
        return ModelCatalog.entries(configService.collaborativeDataSufficient());
    }

    @CacheEvict(cacheNames = ma.isga.sth.config.CacheConfig.RECO_GLOBAL, allEntries = true)
    @Transactional
    public ModelDto decide(Long id, ModelDecision d) {
        ModelVersion mv = models.findById(id).orElseThrow(() -> ApiException.notFound("Version de modèle"));
        if (d.status() == Enums.ModelStatus.CANDIDATE) throw ApiException.badRequest("Statut cible invalide");
        if (d.status() == Enums.ModelStatus.VALIDATED && evaluations.findByModelVersionIdOrderByKAsc(id).isEmpty()) {
            throw ApiException.badRequest("Impossible de valider un modèle sans évaluation offline");
        }
        Enums.ModelStatus old = mv.getStatus();
        mv.setStatus(d.status());
        mv.setNotes(d.notes());
        mv.setValidatedBy(CurrentUser.get().map(u -> u.email()).orElse("system"));
        mv.setValidatedAt(Instant.now());
        if (d.status() != Enums.ModelStatus.VALIDATED && mv.isDefault()) mv.setDefault(false);
        audit.log("MODEL_DECISION", mv.getModelName() + ":" + mv.getVersion(), old + " -> " + d.status());
        return toDto(mv);
    }

    /** Définit la version stable de référence (utilisée en mode DEFAULT et comme repli). */
    @CacheEvict(cacheNames = ma.isga.sth.config.CacheConfig.RECO_GLOBAL, allEntries = true)
    @Transactional
    public ModelDto setDefault(Long id) {
        ModelVersion mv = models.findById(id).orElseThrow(() -> ApiException.notFound("Version de modèle"));
        if (mv.getStatus() != Enums.ModelStatus.VALIDATED) throw ApiException.badRequest("Seule une version validée peut être la référence");
        models.findByModelNameAndIsDefaultTrue(mv.getModelName()).forEach(o -> o.setDefault(false));
        mv.setDefault(true);
        audit.log("MODEL_SET_DEFAULT", mv.getModelName() + ":" + mv.getVersion(), null);
        return toDto(mv);
    }

    public Map<String, Object> train(TrainRequest req) {
        try {
            Map<String, Object> r = ml.train(req.models(), Boolean.TRUE.equals(req.autoApprove()));
            audit.log("MODEL_TRAIN", String.valueOf(req.models()), String.valueOf(r));
            return r;
        } catch (Exception e) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Service ML indisponible : " + e.getMessage());
        }
    }

    public Map<String, Object> mlHealth() {
        try {
            return ml.health();
        } catch (Exception e) {
            return Map.of("status", "DOWN", "error", String.valueOf(e.getMessage()));
        }
    }

    ModelDto toDto(ModelVersion m) {
        List<EvaluationDto> evals = evaluations.findByModelVersionIdOrderByKAsc(m.getId()).stream()
                .map(ModelRegistryService::toDto).toList();
        return new ModelDto(m.getId(), m.getModelName(), m.getVersion(), m.getStatus(), m.isDefault(), m.getTrainedAt(),
                m.getParams(), m.getMetrics(), m.getMlflowRunId(), m.getNUsers(), m.getNItems(), m.getNInteractions(),
                m.isPassesGate(), m.getValidatedBy(), m.getValidatedAt(), m.getNotes(), evals);
    }

    static EvaluationDto toDto(ModelEvaluation e) {
        return new EvaluationDto(e.getK(), e.getPrecisionAtK(), e.getRecallAtK(), e.getNdcgAtK(), e.getMapAtK(), e.getMrr(),
                e.getCoverage(), e.getDiversity(), e.getNovelty(), e.getNEvalUsers(), e.getSplitAt());
    }
}
