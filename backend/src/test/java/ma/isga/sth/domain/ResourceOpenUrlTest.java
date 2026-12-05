package ma.isga.sth.domain;

import ma.isga.sth.service.Slugs;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/** « Ouvrir la source » doit ouvrir l'URL exacte, pas l'URL normalisée de dédoublonnage. */
class ResourceOpenUrlTest {
    @Test
    void openUrlPrefersTheOriginalUrl() {
        String raw = "https://www.php.net/manual/en/";
        Resource r = new Resource();
        r.setCanonicalUrl(Slugs.canonicalUrl(raw));
        assertNotEquals(raw, r.getCanonicalUrl(), "la normalisation retire « www. » et le slash final");
        assertEquals(r.getCanonicalUrl(), r.openUrl(), "sans URL d'origine : URL canonique");
        r.setSourceUrl(raw);
        assertEquals(raw, r.openUrl());
        r.setSourceUrl("  ");
        assertEquals(r.getCanonicalUrl(), r.openUrl());
    }
}
