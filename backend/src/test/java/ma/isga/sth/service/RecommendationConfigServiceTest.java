package ma.isga.sth.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.isga.sth.config.AppProperties;
import ma.isga.sth.domain.Enums;
import ma.isga.sth.domain.ModelEvaluation;
import ma.isga.sth.domain.ModelVersion;
import ma.isga.sth.domain.RecommendationConfig;
import ma.isga.sth.repo.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Règles des trois modes (§5.3) : AUTO n'active jamais un modèle non validé et revient au défaut. */
class RecommendationConfigServiceTest {
    ModelVersionRepository models = mock(ModelVersionRepository.class);
    ModelEvaluationRepository evals = mock(ModelEvaluationRepository.class);
    UserEventRepository events = mock(UserEventRepository.class);
    RecommendationConfigService svc;

    @BeforeEach
    void setUp() {
        AppProperties props = new AppProperties(null, List.of(), null, null, null,
                new AppProperties.Ml("http://ml", "t", 1000, 500, 30), null, null, null);
        svc = new RecommendationConfigService(mock(RecommendationConfigRepository.class),
                mock(RecommendationConfigHistoryRepository.class), models, evals, events, mock(AuditService.class),
                props, new ObjectMapper());
        when(models.findFirstByModelNameAndStatusOrderByTrainedAtDesc(anyString(), any())).thenReturn(Optional.empty());
        when(models.findFirstByModelNameAndIsDefaultTrue(anyString())).thenReturn(Optional.empty());
    }

    private RecommendationConfig cfg(Enums.RecoMode mode, String model, String def) {
        RecommendationConfig c = new RecommendationConfig();
        c.setSlot(Enums.RecoSlot.FOR_YOU);
        c.setMode(mode);
        c.setModelName(model);
        c.setDefaultModel(def);
        return c;
    }

    private ModelVersion validated(long id, String name, String version) {
        ModelVersion mv = new ModelVersion();
        mv.setId(id);
        mv.setModelName(name);
        mv.setVersion(version);
        mv.setStatus(Enums.ModelStatus.VALIDATED);
        return mv;
    }

    @Test
    void autoFallsBackToDefaultWhenNoValidatedModel() {
        when(events.countInteractions(any())).thenReturn(10_000L);
        when(events.countDistinctUsers()).thenReturn(100L);
        var r = svc.resolve(cfg(Enums.RecoMode.AUTO, "hybrid", "popularity"));
        assertEquals("popularity", r.model());
        assertEquals(Enums.RecoMode.DEFAULT, r.mode());
    }

    @Test
    void autoPicksBestValidatedAndSkipsCollaborativeWhenDataIsScarce() {
        when(events.countInteractions(any())).thenReturn(50L);       // < 500 : collaboratif exclu
        when(events.countDistinctUsers()).thenReturn(5L);
        when(models.findFirstByModelNameAndStatusOrderByTrainedAtDesc(eq("content"), eq(Enums.ModelStatus.VALIDATED)))
                .thenReturn(Optional.of(validated(1, "content", "v1")));
        when(models.findFirstByModelNameAndStatusOrderByTrainedAtDesc(eq("als"), eq(Enums.ModelStatus.VALIDATED)))
                .thenReturn(Optional.of(validated(2, "als", "v1")));
        ModelEvaluation e1 = new ModelEvaluation(); e1.setNdcgAtK(0.10);
        ModelEvaluation e2 = new ModelEvaluation(); e2.setNdcgAtK(0.90);
        when(evals.findFirstByModelVersionIdAndK(1L, 10)).thenReturn(Optional.of(e1));
        when(evals.findFirstByModelVersionIdAndK(2L, 10)).thenReturn(Optional.of(e2));

        var r = svc.resolve(cfg(Enums.RecoMode.AUTO, "hybrid", "popularity"));
        assertEquals("content", r.model(), "ALS est meilleur mais non éligible faute de données");
        assertEquals(Enums.RecoMode.AUTO, r.mode());
    }

    @Test
    void manualWithoutValidatedVersionFallsBackToDefault() {
        var r = svc.resolve(cfg(Enums.RecoMode.MANUAL, "als", "popularity"));
        assertEquals("popularity", r.model());
        assertTrue(r.reason().contains("repli"));
    }

    @Test
    void manualHeuristicModelIsUsedDirectly() {
        var r = svc.resolve(cfg(Enums.RecoMode.MANUAL, "popularity", "popularity"));
        assertEquals("popularity", r.model());
        assertEquals(Enums.RecoMode.MANUAL, r.mode());
    }
}
