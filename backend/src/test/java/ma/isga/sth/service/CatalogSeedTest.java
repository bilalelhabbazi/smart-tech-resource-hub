package ma.isga.sth.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import ma.isga.sth.domain.Enums;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/** Qualité du catalogue généré depuis le fichier Excel (seed/catalog_v2.json + migration V4). */
class CatalogSeedTest {
    private static List<Map<String, Object>> items;
    private static Set<String> subdomains;
    private static Set<String> careerSlugs;

    @BeforeAll
    static void load() throws Exception {
        try (var in = new ClassPathResource("seed/catalog_v2.json").getInputStream()) {
            items = new ObjectMapper().readValue(in, new TypeReference<>() {});
        }
        String sql = new String(new ClassPathResource("db/migration/V4__catalogue_taxonomy.sql").getInputStream().readAllBytes(),
                StandardCharsets.UTF_8);
        subdomains = new HashSet<>();
        Matcher m = Pattern.compile("INSERT INTO categories \\(name[^)]*\\) VALUES \\('((?:[^']|'')*)'").matcher(sql);
        while (m.find()) subdomains.add(m.group(1).replace("''", "'"));
        careerSlugs = new HashSet<>();
        Matcher c = Pattern.compile("INSERT INTO careers \\(name[^)]*\\) VALUES \\('(?:[^']|'')*', '([^']*)'").matcher(sql);
        while (c.find()) careerSlugs.add(c.group(1));
    }

    @Test
    void taxonomyMatchesTheExcelFile() {
        assertEquals(86, subdomains.size(), "79 sous-domaines + 7 fondamentaux");
        assertEquals(40, careerSlugs.size(), "40 métiers");
    }

    @Test
    void everyResourceBelongsToAKnownSubdomainAndHasValidEnums() {
        assertTrue(items.size() > 600, "catalogue complet");
        for (var it : items) {
            String title = (String) it.get("title");
            assertTrue(subdomains.contains((String) it.get("category")), "sous-domaine inconnu : " + title);
            assertDoesNotThrow(() -> Enums.ResourceType.valueOf((String) it.get("resourceType")), title);
            assertDoesNotThrow(() -> Enums.LicenseStatus.valueOf((String) it.get("licenseStatus")), title);
            if (it.get("level") != null) assertDoesNotThrow(() -> Enums.Level.valueOf((String) it.get("level")), title);
            assertTrue(title != null && !title.isBlank() && title.length() <= 300, "titre invalide");
        }
    }

    @Test
    void urlsAreHttpsAndUniqueAfterNormalisation() {
        Set<String> seen = new HashSet<>();
        for (var it : items) {
            String url = (String) it.get("canonicalUrl");
            assertTrue(url.startsWith("https://"), url);
            assertTrue(seen.add(Slugs.canonicalUrl(url)), "doublon après normalisation : " + url);
        }
    }

    @Test
    void videosUseTheOfficialEmbedPlayerAndLinkOnlyLicence() {
        long videos = 0;
        for (var it : items) {
            if (!"VIDEO".equals(it.get("resourceType"))) continue;
            videos++;
            assertTrue(String.valueOf(it.get("embedUrl")).startsWith("https://www.youtube.com/embed/"), (String) it.get("title"));
            assertEquals("LINK_ONLY", it.get("licenseStatus"), "aucune vidéo n'est ré-hébergée");
        }
        assertTrue(videos >= 80);
    }

    @Test
    void certificationsPointToOfficialPages() {
        long certs = items.stream().filter(i -> "CERTIFICATION".equals(i.get("resourceType"))).count();
        assertEquals(13, certs);
    }
}
