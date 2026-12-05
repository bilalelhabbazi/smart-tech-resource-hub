package ma.isga.sth.connector;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ma.isga.sth.domain.Enums;
import ma.isga.sth.domain.Source;
import ma.isga.sth.dto.ResourceDtos.ResourceUpsert;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.HtmlUtils;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;
import java.util.zip.GZIPInputStream;

/** Stack Exchange API — questions les mieux notées d'un tag (contenu CC BY-SA, attribution requise). */
@Component
public class StackExchangeConnector implements Connector {
    private final RestClient http;
    private final ObjectMapper mapper;

    public StackExchangeConnector(RestClient externalRestClient, ObjectMapper mapper) {
        this.http = externalRestClient;
        this.mapper = mapper;
    }

    @Override
    public String key() {
        return "STACKEXCHANGE";
    }

    @Override
    public List<ResourceUpsert> fetch(Source source, int limit) {
        String tag = source.getSyncQuery() == null || source.getSyncQuery().isBlank() ? "python" : source.getSyncQuery();
        String uri = UriComponentsBuilder.fromHttpUrl("https://api.stackexchange.com/2.3/questions")
                .queryParam("order", "desc").queryParam("sort", "votes").queryParam("tagged", tag)
                .queryParam("site", "stackoverflow").queryParam("pagesize", Math.min(limit, 100))
                .encode().toUriString();
        byte[] raw = http.get().uri(java.net.URI.create(uri)).header("Accept-Encoding", "gzip").retrieve().body(byte[].class);
        JsonNode body = parse(raw);
        List<ResourceUpsert> out = new ArrayList<>();
        if (body == null || !body.has("items")) return out;
        for (JsonNode it : body.get("items")) {
            Set<String> tags = new LinkedHashSet<>();
            it.path("tags").forEach(t -> tags.add(t.asText()));
            long created = it.path("creation_date").asLong(0);
            String author = it.path("owner").path("display_name").asText(null);
            out.add(new ResourceUpsert(
                    HtmlUtils.htmlUnescape(it.path("title").asText("")),
                    "Question Stack Overflow — score " + it.path("score").asInt() + ", " + it.path("answer_count").asInt()
                            + " réponse(s)" + (it.path("is_answered").asBoolean() ? ", résolue" : ""),
                    it.path("link").asText(), null, null, Enums.ResourceType.ARTICLE, null, null, "en", null,
                    author == null ? null : HtmlUtils.htmlUnescape(author), "Stack Exchange",
                    created > 0 ? LocalDate.ofInstant(Instant.ofEpochSecond(created), ZoneOffset.UTC) : null,
                    "CC BY-SA 4.0", Enums.LicenseStatus.ATTRIBUTION_REQUIRED,
                    author == null ? "Stack Overflow" : HtmlUtils.htmlUnescape(author) + " — Stack Overflow",
                    "Attribution requise (auteur + lien) en cas de réutilisation du contenu.",
                    Set.of(tag), tags, source.getName(), String.valueOf(it.path("question_id").asLong()), null));
        }
        return out;
    }

    private JsonNode parse(byte[] raw) {
        if (raw == null) return null;
        try {
            InputStream in = new ByteArrayInputStream(raw);
            if (raw.length > 2 && (raw[0] & 0xff) == 0x1f && (raw[1] & 0xff) == 0x8b) in = new GZIPInputStream(in);
            return mapper.readTree(in);
        } catch (IOException e) {
            throw new IllegalStateException("Réponse Stack Exchange illisible", e);
        }
    }
}
