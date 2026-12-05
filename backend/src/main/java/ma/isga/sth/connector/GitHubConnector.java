package ma.isga.sth.connector;

import com.fasterxml.jackson.databind.JsonNode;
import ma.isga.sth.config.AppProperties;
import ma.isga.sth.domain.Enums;
import ma.isga.sth.domain.Source;
import ma.isga.sth.dto.ResourceDtos.ResourceUpsert;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.LocalDate;
import java.util.*;

/** GitHub REST API — recherche de dépôts (https://docs.github.com/en/rest/search/search). */
@Component
public class GitHubConnector implements Connector {
    private static final Map<String, String> LANGUAGE_CATEGORY = Map.of(
            "Python", "Python", "Java", "Java", "JavaScript", "JavaScript", "TypeScript", "JavaScript",
            "Jupyter Notebook", "Data & IA", "Shell", "Outils développeur", "Go", "Cloud & DevOps",
            "Dockerfile", "Cloud & DevOps", "HCL", "Cloud & DevOps", "SQL", "Bases de données");

    private final RestClient http;
    private final String token;

    public GitHubConnector(RestClient externalRestClient, AppProperties props) {
        this.http = externalRestClient;
        this.token = props.connectors().githubToken();
    }

    @Override
    public String key() {
        return "GITHUB";
    }

    @Override
    public List<ResourceUpsert> fetch(Source source, int limit) {
        String q = source.getSyncQuery() == null || source.getSyncQuery().isBlank()
                ? "topic:tutorial stars:>1000" : source.getSyncQuery();
        String uri = UriComponentsBuilder.fromHttpUrl("https://api.github.com/search/repositories")
                .queryParam("q", q).queryParam("sort", "stars").queryParam("order", "desc")
                .queryParam("per_page", Math.min(limit, 100)).encode().toUriString();
        var req = http.get().uri(java.net.URI.create(uri))
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28");
        if (token != null && !token.isBlank()) req = req.header("Authorization", "Bearer " + token);
        JsonNode body = req.retrieve().body(JsonNode.class);

        List<ResourceUpsert> out = new ArrayList<>();
        if (body == null || !body.has("items")) return out;
        for (JsonNode it : body.get("items")) {
            String language = text(it, "language");
            Set<String> techs = new LinkedHashSet<>();
            if (language != null) techs.add(language);
            Set<String> tags = new LinkedHashSet<>();
            it.path("topics").forEach(t -> tags.add(t.asText()));
            String spdx = it.path("license").isObject() ? text(it.path("license"), "spdx_id") : null;
            String pushed = text(it, "pushed_at");
            String desc = text(it, "description");
            out.add(new ResourceUpsert(
                    text(it, "full_name"),
                    (desc == null ? "" : desc) + " — ★ " + it.path("stargazers_count").asLong(),
                    text(it, "html_url"), null, it.path("owner").path("avatar_url").asText(null),
                    Enums.ResourceType.REPOSITORY, LANGUAGE_CATEGORY.getOrDefault(language, "Outils développeur"),
                    null, "en", null, it.path("owner").path("login").asText(null), "GitHub",
                    pushed != null ? LocalDate.parse(pushed.substring(0, 10)) : null,
                    spdx, Licenses.fromSpdx(spdx), null,
                    "Dépôt référencé via l'API GitHub ; consulter la licence du dépôt avant toute réutilisation.",
                    techs, tags, source.getName(), String.valueOf(it.path("id").asLong()), null));
        }
        return out;
    }

    private static String text(JsonNode n, String field) {
        JsonNode v = n.get(field);
        return v == null || v.isNull() ? null : v.asText();
    }
}
