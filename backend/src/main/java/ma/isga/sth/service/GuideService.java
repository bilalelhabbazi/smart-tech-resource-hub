package ma.isga.sth.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Guides intégrés à la plateforme (classpath : guides/user.json et guides/admin.json).
 * Le contenu n'est pas embarqué dans le frontend : chaque guide n'est servi qu'au rôle concerné.
 */
@Service
public class GuideService {
    public enum Audience { USER, ADMIN }

    private final ObjectMapper mapper;
    private final Map<Audience, JsonNode> cache = new ConcurrentHashMap<>();

    public GuideService(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public JsonNode guide(Audience audience) {
        return cache.computeIfAbsent(audience, this::load);
    }

    private JsonNode load(Audience audience) {
        String path = "guides/" + audience.name().toLowerCase() + ".json";
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return mapper.readTree(in);
        } catch (IOException e) {
            throw new UncheckedIOException("Guide introuvable : " + path, e);
        }
    }
}
