package ma.isga.sth.web;

import ma.isga.sth.domain.Enums.RecoSlot;
import ma.isga.sth.dto.RecoDtos.RecommendationResponse;
import ma.isga.sth.security.CurrentUser;
import ma.isga.sth.service.RecommendationService;
import org.springframework.web.bind.annotation.*;

import java.util.Locale;

/** GET /api/recommendations?slot=for-you — listes de découverte. */
@RestController
@RequestMapping("/api/recommendations")
public class RecommendationController {
    private final RecommendationService reco;

    public RecommendationController(RecommendationService reco) {
        this.reco = reco;
    }

    @GetMapping
    public RecommendationResponse get(@RequestParam(defaultValue = "for-you") String slot,
                                      @RequestParam(required = false) Long resourceId,
                                      @RequestParam(required = false) String technology,
                                      @RequestParam(required = false) Integer limit,
                                      @RequestHeader(value = "X-Session-Id", required = false) String sessionId) {
        RecoSlot s = RecoSlot.valueOf(slot.trim().toUpperCase(Locale.ROOT).replace('-', '_'));
        return reco.recommend(s, CurrentUser.id().orElse(null), sessionId, resourceId, technology, limit);
    }
}
