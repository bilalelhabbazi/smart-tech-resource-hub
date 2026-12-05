package ma.isga.sth.connector;

import com.fasterxml.jackson.databind.JsonNode;
import ma.isga.sth.config.AppProperties;
import ma.isga.sth.domain.Enums;
import ma.isga.sth.domain.Source;
import ma.isga.sth.dto.ResourceDtos.ResourceUpsert;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.HtmlUtils;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * YouTube Data API v3 — search.list (coût : 100 unités de quota par appel).
 * Les vidéos sont consultées via le lecteur officiel (embed) ; aucune vidéo n'est téléchargée ni ré-hébergée.
 */
@Component
public class YouTubeConnector implements Connector {
    private final RestClient http;
    private final String apiKey;

    public YouTubeConnector(RestClient externalRestClient, AppProperties props) {
        this.http = externalRestClient;
        this.apiKey = props.connectors().youtubeApiKey();
    }

    @Override
    public String key() {
        return "YOUTUBE";
    }

    @Override
    public List<ResourceUpsert> fetch(Source source, int limit) {
        if (apiKey == null || apiKey.isBlank()) throw new IllegalStateException("YOUTUBE_API_KEY non configurée");
        String q = source.getSyncQuery() == null || source.getSyncQuery().isBlank() ? "python tutorial" : source.getSyncQuery();
        String uri = UriComponentsBuilder.fromHttpUrl("https://www.googleapis.com/youtube/v3/search")
                .queryParam("part", "snippet").queryParam("type", "video").queryParam("videoEmbeddable", "true")
                .queryParam("maxResults", Math.min(limit, 50)).queryParam("q", q).queryParam("key", apiKey)
                .encode().toUriString();
        JsonNode body = http.get().uri(java.net.URI.create(uri)).retrieve().body(JsonNode.class);
        List<ResourceUpsert> out = new ArrayList<>();
        if (body == null || !body.has("items")) return out;
        for (JsonNode it : body.get("items")) {
            String id = it.path("id").path("videoId").asText(null);
            if (id == null) continue;
            JsonNode sn = it.path("snippet");
            String published = sn.path("publishedAt").asText(null);
            out.add(new ResourceUpsert(
                    HtmlUtils.htmlUnescape(sn.path("title").asText("")),
                    HtmlUtils.htmlUnescape(sn.path("description").asText("")),
                    "https://www.youtube.com/watch?v=" + id,
                    "https://www.youtube.com/embed/" + id,
                    sn.path("thumbnails").path("medium").path("url").asText(null),
                    Enums.ResourceType.VIDEO, null, null, sn.path("defaultAudioLanguage").asText(null), null,
                    sn.path("channelTitle").asText(null), sn.path("channelTitle").asText(null),
                    published != null ? LocalDate.parse(published.substring(0, 10)) : null,
                    "Licence YouTube standard", Enums.LicenseStatus.LINK_ONLY, sn.path("channelTitle").asText(null),
                    "Lecture via le lecteur YouTube officiel uniquement.",
                    Set.of(), Set.of(q.toLowerCase()), source.getName(), id, null));
        }
        return out;
    }
}
