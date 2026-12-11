package ma.isga.sth.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ma.isga.sth.service.GuideService.Audience;
import ma.isga.sth.web.GuideController;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Contenu des guides et séparation des accès par rôle. */
class GuideServiceTest {
    private final GuideService service = new GuideService(new ObjectMapper());

    @Test
    void eachGuideIsWellFormedAndTargetsItsRole() {
        for (Audience a : Audience.values()) {
            JsonNode g = service.guide(a);
            assertEquals(a.name(), g.path("audience").asText());
            assertFalse(g.path("title").asText().isBlank());
            assertTrue(g.path("sections").size() >= 5, "guide " + a + " trop court");
            Set<String> ids = new HashSet<>();
            for (JsonNode s : g.path("sections")) {
                assertTrue(ids.add(s.path("id").asText()), "identifiant de section en double : " + s.path("id"));
                assertFalse(s.path("title").asText().isBlank());
                assertTrue(s.has("steps") || s.has("items"), "section vide : " + s.path("id"));
            }
        }
    }

    @Test
    void adminGuideIsServedOnlyUnderTheAdminPrefix() throws Exception {
        String user = GuideController.class.getMethod("userGuide").getAnnotation(GetMapping.class).value()[0];
        String admin = GuideController.class.getMethod("adminGuide").getAnnotation(GetMapping.class).value()[0];
        assertTrue(admin.startsWith("/api/admin/"), "protégé par hasRole(ADMIN) dans SecurityConfig");
        assertTrue(user.startsWith("/api/me/"), "réservé aux comptes connectés");
        assertNotSame(service.guide(Audience.USER), service.guide(Audience.ADMIN));
    }
}
