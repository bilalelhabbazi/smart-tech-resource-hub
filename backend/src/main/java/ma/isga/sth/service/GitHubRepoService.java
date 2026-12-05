package ma.isga.sth.service;

import com.fasterxml.jackson.databind.JsonNode;
import ma.isga.sth.config.AppProperties;
import ma.isga.sth.config.CacheConfig;
import ma.isga.sth.domain.Enums;
import ma.isga.sth.domain.Resource;
import ma.isga.sth.dto.ContentDtos.RepoContent;
import ma.isga.sth.dto.ContentDtos.RepoEntry;
import ma.isga.sth.dto.ContentDtos.RepoView;
import ma.isga.sth.repo.ResourceRepository;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Explorateur de dépôts GitHub intégré (API REST officielle) : README rendu, arborescence, fichiers.
 * Les réponses sont mises en cache (Redis, 1 h) pour respecter les quotas de l'API (60 req/h sans jeton).
 */
@Service
public class GitHubRepoService {
    private static final Pattern REPO = Pattern.compile("^https://(?:www\\.)?github\\.com/([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+?)(?:\\.git)?(?:/.*)?$");
    private static final long MAX_FILE = 400_000;
    private static final Set<String> IMAGE_EXT = Set.of("png", "jpg", "jpeg", "gif", "svg", "webp", "ico", "bmp");
    private static final Map<String, String> LANG = Map.ofEntries(
            Map.entry("py", "python"), Map.entry("java", "java"), Map.entry("js", "javascript"), Map.entry("ts", "typescript"),
            Map.entry("tsx", "tsx"), Map.entry("jsx", "jsx"), Map.entry("json", "json"), Map.entry("yml", "yaml"),
            Map.entry("yaml", "yaml"), Map.entry("xml", "xml"), Map.entry("html", "html"), Map.entry("css", "css"),
            Map.entry("sql", "sql"), Map.entry("sh", "bash"), Map.entry("go", "go"), Map.entry("rs", "rust"),
            Map.entry("c", "c"), Map.entry("cpp", "cpp"), Map.entry("kt", "kotlin"), Map.entry("rb", "ruby"),
            Map.entry("php", "php"), Map.entry("md", "markdown"), Map.entry("toml", "toml"), Map.entry("dockerfile", "dockerfile"));

    private final ResourceRepository resources;
    private final RestClient http;
    private final String token;

    public GitHubRepoService(ResourceRepository resources, RestClient externalRestClient, AppProperties props) {
        this.resources = resources;
        this.http = externalRestClient;
        this.token = props.connectors().githubToken();
    }

    public static Optional<String[]> parse(String url) {
        if (url == null) return Optional.empty();
        Matcher m = REPO.matcher(url.trim());
        return m.matches() ? Optional.of(new String[]{m.group(1), m.group(2)}) : Optional.empty();
    }

    private String[] repoOf(Long resourceId) {
        Resource r = resources.findById(resourceId).orElseThrow(() -> ApiException.notFound("Ressource"));
        if (r.getStatus() != Enums.ResourceStatus.ACTIVE) throw ApiException.notFound("Ressource");
        return parse(r.getCanonicalUrl()).orElseThrow(() -> ApiException.badRequest("Cette ressource n'est pas un dépôt GitHub"));
    }

    @Cacheable(cacheNames = CacheConfig.REPO_VIEW, key = "#resourceId")
    public RepoView view(Long resourceId) {
        String[] or = repoOf(resourceId);
        JsonNode j = get("/repos/" + or[0] + "/" + or[1], "application/vnd.github+json", JsonNode.class);
        String branch = j.path("default_branch").asText("main");
        String readme = null;
        try {
            String raw = get("/repos/" + or[0] + "/" + or[1] + "/readme", "application/vnd.github.html", String.class);
            readme = rewrite(raw, or[0], or[1], branch, "");
        } catch (ApiException e) {
            if (e.getStatus() != HttpStatus.NOT_FOUND) throw e;
        }
        List<String> topics = new ArrayList<>();
        j.path("topics").forEach(t -> topics.add(t.asText()));
        return new RepoView(or[0], or[1], j.path("full_name").asText(), j.path("description").asText(null),
                j.path("stargazers_count").asLong(), j.path("forks_count").asLong(), j.path("open_issues_count").asLong(),
                j.path("license").isObject() ? j.path("license").path("spdx_id").asText(null) : null, branch, topics,
                j.path("language").asText(null), j.path("owner").path("avatar_url").asText(null),
                j.path("pushed_at").asText(null), readme, j.path("html_url").asText());
    }

    @Cacheable(cacheNames = CacheConfig.REPO_CONTENT, key = "#resourceId + ':' + (#path == null ? '' : #path)")
    public RepoContent contents(Long resourceId, String path) {
        String[] or = repoOf(resourceId);
        String p = normalizePath(path);
        // « HEAD » désigne la branche par défaut (évite un appel API supplémentaire)
        String branch = "HEAD";
        String api = "/repos/" + or[0] + "/" + or[1] + "/contents/" + p;
        JsonNode j = get(api, "application/vnd.github+json", JsonNode.class);
        String webBase = "https://github.com/" + or[0] + "/" + or[1];
        if (j.isArray()) {
            List<RepoEntry> entries = new ArrayList<>();
            j.forEach(e -> entries.add(new RepoEntry(e.path("name").asText(), e.path("path").asText(), e.path("type").asText(),
                    e.path("size").asLong())));
            entries.sort(Comparator.comparing((RepoEntry e) -> !"dir".equals(e.type())).thenComparing(e -> e.name().toLowerCase(Locale.ROOT)));
            return new RepoContent(p, "dir", entries, null, null, null, null, 0, false, false, null, webBase + "/tree/" + branch + "/" + p);
        }
        String name = j.path("name").asText();
        long size = j.path("size").asLong();
        String ext = name.contains(".") ? name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT) : name.toLowerCase(Locale.ROOT);
        String rawUrl = "https://raw.githubusercontent.com/" + or[0] + "/" + or[1] + "/" + branch + "/" + p;
        String htmlUrl = webBase + "/blob/" + branch + "/" + p;
        if (IMAGE_EXT.contains(ext)) {
            return new RepoContent(p, "file", null, name, null, null, null, size, false, false, rawUrl, htmlUrl);
        }
        if (size > MAX_FILE) {
            return new RepoContent(p, "file", null, name, null, null, null, size, true, false, null, htmlUrl);
        }
        if (ext.equals("md") || ext.equals("markdown")) {
            String html = get(api, "application/vnd.github.html", String.class);
            String dir = p.contains("/") ? p.substring(0, p.lastIndexOf('/')) : "";
            return new RepoContent(p, "file", null, name, rewrite(html, or[0], or[1], branch, dir), null, "markdown",
                    size, false, false, null, htmlUrl);
        }
        byte[] bytes = Base64.getMimeDecoder().decode(j.path("content").asText(""));
        boolean binary = false;
        for (int i = 0; i < Math.min(bytes.length, 8000); i++) if (bytes[i] == 0) { binary = true; break; }
        return new RepoContent(p, "file", null, name, null, binary ? null : new String(bytes, StandardCharsets.UTF_8),
                LANG.getOrDefault(ext, "text"), size, false, binary, null, htmlUrl);
    }

    /** Images relatives → raw.githubusercontent ; liens internes au dépôt → navigation dans l'explorateur. */
    private static String rewrite(String html, String owner, String repo, String branch, String dir) {
        if (html == null) return null;
        String rawBase = "https://raw.githubusercontent.com/" + owner + "/" + repo + "/" + branch + "/" + (dir.isEmpty() ? "" : dir + "/");
        String blobBase = "https://github.com/" + owner + "/" + repo + "/blob/" + branch + "/" + (dir.isEmpty() ? "" : dir + "/");
        Document doc = HtmlSanitizer.clean(html, blobBase);
        String prefix = "https://github.com/" + owner + "/" + repo + "/";
        for (Element img : doc.select("img[src]")) {
            String src = img.absUrl("src");
            if (src.startsWith(prefix + "blob/") || src.startsWith(prefix + "raw/")) {
                src = "https://raw.githubusercontent.com/" + owner + "/" + repo + "/" + src.substring(prefix.length() + 5).replaceFirst("^/", "");
            }
            if (src.isEmpty()) src = rawBase + img.attr("src");
            img.attr("src", src);
        }
        Pattern internal = Pattern.compile("^" + Pattern.quote(prefix) + "(?:blob|tree)/[^/]+/([^#?]*)");
        for (Element a : doc.select("a[href]")) {
            String href = a.absUrl("href");
            Matcher m = internal.matcher(href);
            if (m.find()) {
                String path = URI.create("x:/" + m.group(1)).normalize().getPath();
                a.attr("data-repo-path", path.startsWith("/") ? path.substring(1) : path);
            }
            a.attr("href", href);
        }
        return doc.body().html();
    }

    private static String normalizePath(String path) {
        if (path == null) return "";
        String p = path.replace('\\', '/').replaceAll("^/+", "").replaceAll("/+$", "");
        if (p.contains("..")) throw ApiException.badRequest("Chemin invalide");
        return p;
    }

    private <T> T get(String uri, String accept, Class<T> type) {
        try {
            var req = http.get().uri(URI.create("https://api.github.com" + uri.replace(" ", "%20")))
                    .header("Accept", accept).header("X-GitHub-Api-Version", "2022-11-28");
            if (token != null && !token.isBlank()) req = req.header("Authorization", "Bearer " + token);
            return req.retrieve().body(type);
        } catch (HttpClientErrorException.NotFound e) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Introuvable sur GitHub");
        } catch (HttpClientErrorException.Forbidden | HttpClientErrorException.TooManyRequests e) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS,
                    "Quota de l'API GitHub atteint : configurez GITHUB_TOKEN ou réessayez plus tard");
        }
    }
}
