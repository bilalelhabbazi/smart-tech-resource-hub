package ma.isga.sth.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SlugsTest {
    @Test
    void slugifyRemovesAccentsAndSymbols() {
        assertEquals("cybersecurite-defensive", Slugs.slugify("Cybersécurité défensive"));
        assertEquals("csharp", Slugs.slugify("C#"));
        assertEquals("node-js", Slugs.slugify("Node.js"));
    }

    @Test
    void canonicalUrlNormalizesForDuplicateDetection() {
        assertEquals("https://github.com/org/repo", Slugs.canonicalUrl("http://www.github.com/org/repo/"));
        assertEquals("https://docs.python.org/3/tutorial", Slugs.canonicalUrl("https://docs.python.org/3/tutorial/?utm_source=x#intro"));
        assertEquals("https://www.youtube.com/watch?v=abc", Slugs.canonicalUrl("https://youtube.com/watch?v=abc&utm_medium=y"));
    }
}
