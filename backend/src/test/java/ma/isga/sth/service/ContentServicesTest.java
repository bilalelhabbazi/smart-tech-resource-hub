package ma.isga.sth.service;

import org.jsoup.nodes.Document;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Règles de sécurité du lecteur intégré et de l'explorateur de dépôts. */
class ContentServicesTest {
    @Test
    void readerOnlyAllowsTheResourceSite() {
        assertTrue(ReaderService.sameSite("www.python.org", "python.org"));
        assertTrue(ReaderService.sameSite("docs.python.org", "docs.python.org"));
        assertFalse(ReaderService.sameSite("evil.com", "docs.python.org"));
        assertFalse(ReaderService.sameSite("docs.python.org.evil.com", "docs.python.org"));
        assertEquals("developer.mozilla.org", ReaderService.hostOf("https://developer.mozilla.org/en-US/docs/Web"));
    }

    @Test
    void readerRefusesPrivateAddresses() {
        assertThrows(IllegalArgumentException.class, () -> ReaderService.assertPublic("127.0.0.1"));
        assertThrows(IllegalArgumentException.class, () -> ReaderService.assertPublic("10.0.0.5"));
        assertThrows(IllegalArgumentException.class, () -> ReaderService.assertPublic("192.168.1.10"));
    }

    @Test
    void sanitizerRemovesScriptsAndResolvesLinks() {
        Document d = HtmlSanitizer.clean("<p onclick=\"x()\">Hi <a href=\"/guide\">g</a><script>alert(1)</script>"
                + "<img src=\"a.png\" onerror=\"x()\"><pre class=\"lang-py\"><code class=\"python\">print(1)</code></pre></p>",
                "https://docs.python.org/3/");
        String html = d.body().html();
        assertFalse(html.contains("script"));
        assertFalse(html.contains("onclick"));
        assertFalse(html.contains("onerror"));
        assertTrue(html.contains("https://docs.python.org/guide"));
        assertTrue(html.contains("https://docs.python.org/3/a.png"));
        assertTrue(html.contains("class=\"python\""));
    }

    @Test
    void githubRepositoryUrlsAreRecognised() {
        assertArrayEquals(new String[]{"TheAlgorithms", "Python"},
                GitHubRepoService.parse("https://github.com/TheAlgorithms/Python").orElseThrow());
        assertArrayEquals(new String[]{"huggingface", "transformers"},
                GitHubRepoService.parse("https://github.com/huggingface/transformers/tree/main/docs").orElseThrow());
        assertTrue(GitHubRepoService.parse("https://docs.github.com/en/actions").isEmpty());
    }
}
