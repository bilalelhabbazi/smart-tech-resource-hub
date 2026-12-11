package ma.isga.sth.web;

import com.fasterxml.jackson.databind.JsonNode;
import ma.isga.sth.service.GuideService;
import ma.isga.sth.service.GuideService.Audience;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Guides d'utilisation. Accès contrôlé par SecurityConfig :
 * /api/me/** exige un compte connecté, /api/admin/** le rôle ADMIN.
 */
@RestController
public class GuideController {
    private final GuideService guides;

    public GuideController(GuideService guides) {
        this.guides = guides;
    }

    /** Guide de l'utilisateur : tout compte connecté. */
    @GetMapping("/api/me/guide")
    public JsonNode userGuide() {
        return guides.guide(Audience.USER);
    }

    /** Guide de l'administrateur : rôle ADMIN uniquement. */
    @GetMapping("/api/admin/guide")
    public JsonNode adminGuide() {
        return guides.guide(Audience.ADMIN);
    }
}
