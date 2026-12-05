package ma.isga.sth.service;

import ma.isga.sth.config.CacheConfig;
import ma.isga.sth.domain.Enums;
import ma.isga.sth.domain.Resource;
import ma.isga.sth.dto.ContentDtos.ReaderPage;
import ma.isga.sth.repo.ResourceRepository;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lecteur intégré : affiche dans la plateforme le contenu principal d'une page de documentation ou de cours,
 * uniquement lorsque la licence de la ressource autorise la réutilisation (avec attribution le cas échéant).
 * Les pages « lien uniquement » ou de licence inconnue ne sont jamais copiées (§12 gouvernance des données).
 * Protection SSRF : seul l'hôte de la ressource est autorisé et les adresses privées sont refusées.
 */
@Service
public class ReaderService {
    private static final Logger log = LoggerFactory.getLogger(ReaderService.class);

    public static final Set<Enums.LicenseStatus> READABLE = EnumSet.of(
            Enums.LicenseStatus.ALLOWED, Enums.LicenseStatus.ATTRIBUTION_REQUIRED, Enums.LicenseStatus.LIMITED_USE);
    private static final int MAX_BYTES = 3 * 1024 * 1024;
    private static final int MIN_WORDS = 60;
    private static final List<String> MAIN_SELECTORS = List.of(
            "main article", "article[role=main]", "[role=main]", "main", "article", ".markdown-body", ".document",
            "#content", ".content", "#main-content", ".main-content", ".post-content", ".entry-content", "body");
    private static final String NOISE = "script, style, noscript, iframe, object, embed, form, button, input, select, "
            + "textarea, nav, header, footer, aside, svg, canvas, [role=navigation], [role=banner], [role=contentinfo], "
            + "[aria-hidden=true], .sidebar, .navbar, .nav, .breadcrumb, .breadcrumbs, .toc, .table-of-contents, "
            + ".cookie, .cookies, .advert, .ads, .newsletter, .share, .social, .skip-link, #sidebar";
    private static final Pattern CHARSET = Pattern.compile("charset=([\\w-]+)", Pattern.CASE_INSENSITIVE);

    private final ResourceRepository resources;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6))
            .followRedirects(HttpClient.Redirect.NEVER).build();

    public ReaderService(ResourceRepository resources) {
        this.resources = resources;
    }

    @Cacheable(cacheNames = CacheConfig.READER, key = "#resourceId + '|' + (#url == null ? '' : #url)",
            unless = "#result == null || !#result.readable()")
    @Transactional(readOnly = true)
    public ReaderPage read(Long resourceId, String url) {
        Resource r = resources.findById(resourceId).orElseThrow(() -> ApiException.notFound("Ressource"));
        if (r.getStatus() != Enums.ResourceStatus.ACTIVE) throw ApiException.notFound("Ressource");
        String target = url == null || url.isBlank() ? r.openUrl() : url.trim();
        String host = hostOf(r.openUrl());
        if (!READABLE.contains(r.getLicenseStatus())) {
            return refused(r, target, "La licence de cette ressource (" + r.getLicenseStatus()
                    + ") n'autorise que le lien vers la source : son contenu ne peut pas être reproduit dans la plateforme.");
        }
        if (!sameSite(hostOf(target), host)) throw ApiException.badRequest("URL hors du site de la ressource");
        try {
            Fetched f = fetch(target, host);
            Document page = Jsoup.parse(f.body, f.finalUrl);
            String title = page.title().isBlank() ? r.getTitle() : page.title();
            String site = page.select("meta[property=og:site_name]").attr("content");
            page.select(NOISE).remove();
            Element main = MAIN_SELECTORS.stream().map(page::selectFirst).filter(e -> e != null && words(e.text()) >= MIN_WORDS)
                    .findFirst().orElse(page.body());
            int wordCount = main == null ? 0 : words(main.text());
            if (main == null || wordCount < MIN_WORDS) {
                return new ReaderPage(r.getId(), f.finalUrl, title, null, site, r.getLicense(), r.getLicenseStatus(),
                        r.getAttribution(), false, "Cette page est une application interactive (contenu généré par JavaScript) : "
                        + "elle ne peut pas être affichée en lecture intégrée.", wordCount, Instant.now());
            }
            Document clean = HtmlSanitizer.clean(main.html(), f.finalUrl);
            for (Element a : clean.select("a[href]")) {
                String abs = a.absUrl("href");
                if (abs.isEmpty()) continue;
                a.attr("href", abs);
                if (sameSite(hostOf(abs), host) && !abs.matches("(?i).*\\.(zip|pdf|png|jpe?g|gif|svg|tar\\.gz|whl|exe)$")) {
                    a.attr("data-reader", "1");   // navigation interne au lecteur
                }
            }
            for (Element img : clean.select("img[src]")) img.attr("src", img.absUrl("src"));
            String html = clean.body().html();
            if (html.length() > 1_500_000) html = html.substring(0, 1_500_000);
            return new ReaderPage(r.getId(), f.finalUrl, title, html, site.isBlank() ? host : site, r.getLicense(),
                    r.getLicenseStatus(), r.getAttribution(), true, null, wordCount, Instant.now());
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            log.info("Lecture impossible de {} : {}", target, e.getMessage());
            return new ReaderPage(r.getId(), target, r.getTitle(), null, host, r.getLicense(), r.getLicenseStatus(),
                    r.getAttribution(), false, "Le site source n'a pas pu être lu (" + e.getMessage() + ").", 0, Instant.now());
        }
    }

    private ReaderPage refused(Resource r, String url, String reason) {
        return new ReaderPage(r.getId(), url, r.getTitle(), null, hostOf(url), r.getLicense(), r.getLicenseStatus(),
                r.getAttribution(), false, reason, 0, Instant.now());
    }

    private record Fetched(String finalUrl, String body) {}

    private Fetched fetch(String url, String allowedHost) throws Exception {
        String current = url;
        for (int hop = 0; hop < 5; hop++) {
            URI uri = URI.create(current);
            if (!"https".equalsIgnoreCase(uri.getScheme()) && !"http".equalsIgnoreCase(uri.getScheme()))
                throw new IllegalArgumentException("schéma non autorisé");
            if (!sameSite(uri.getHost(), allowedHost)) throw new IllegalArgumentException("redirection hors du site");
            assertPublic(uri.getHost());
            HttpRequest req = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(12)).GET()
                    .header("User-Agent", "SmartTechResourceHub-Reader/1.0 (academic project)")
                    .header("Accept", "text/html,application/xhtml+xml").header("Accept-Language", "fr,en;q=0.8").build();
            HttpResponse<InputStream> res = http.send(req, HttpResponse.BodyHandlers.ofInputStream());
            int code = res.statusCode();
            if (code >= 300 && code < 400) {
                String loc = res.headers().firstValue("location").orElseThrow(() -> new IllegalStateException("redirection sans destination"));
                res.body().close();
                current = uri.resolve(loc).toString();
                continue;
            }
            if (code != 200) {
                res.body().close();
                throw new IllegalStateException("HTTP " + code);
            }
            String type = res.headers().firstValue("content-type").orElse("text/html");
            if (!type.toLowerCase(Locale.ROOT).contains("html")) {
                res.body().close();
                throw new IllegalStateException("format non lisible (" + type + ")");
            }
            byte[] bytes = readLimited(res.body());
            Matcher m = CHARSET.matcher(type);
            Charset cs = StandardCharsets.UTF_8;
            if (m.find()) {
                try { cs = Charset.forName(m.group(1)); } catch (Exception ignored) { /* UTF-8 par défaut */ }
            }
            return new Fetched(current, new String(bytes, cs));
        }
        throw new IllegalStateException("trop de redirections");
    }

    private static byte[] readLimited(InputStream in) throws Exception {
        try (in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[16_384];
            int n;
            while ((n = in.read(buf)) != -1) {
                if (out.size() + n > MAX_BYTES) throw new IllegalStateException("page trop volumineuse");
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        }
    }

    /** Refuse les adresses internes (protection SSRF). */
    static void assertPublic(String host) throws Exception {
        for (InetAddress a : InetAddress.getAllByName(host)) {
            if (a.isLoopbackAddress() || a.isSiteLocalAddress() || a.isLinkLocalAddress() || a.isAnyLocalAddress()
                    || a.isMulticastAddress() || a.getHostAddress().startsWith("fc") || a.getHostAddress().startsWith("fd")) {
                throw new IllegalArgumentException("adresse non autorisée");
            }
        }
    }

    static String hostOf(String url) {
        try {
            String h = URI.create(url).getHost();
            return h == null ? "" : h.toLowerCase(Locale.ROOT);
        } catch (Exception e) {
            return "";
        }
    }

    static boolean sameSite(String a, String b) {
        if (a == null || b == null || a.isEmpty()) return false;
        String x = a.startsWith("www.") ? a.substring(4) : a;
        String y = b.startsWith("www.") ? b.substring(4) : b;
        return x.equals(y);
    }

    private static int words(String text) {
        return text == null || text.isBlank() ? 0 : text.trim().split("\\s+").length;
    }
}
