package ma.isga.sth.service;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.safety.Safelist;

/** Nettoyage par liste blanche du HTML tiers avant affichage dans la plateforme (anti-XSS). */
public final class HtmlSanitizer {
    private HtmlSanitizer() {}

    private static final Safelist SAFELIST = Safelist.relaxed()
            .addTags("figure", "figcaption", "kbd", "samp", "var", "mark", "abbr", "details", "summary", "hr", "del", "ins")
            .addAttributes(":all", "id", "title")
            .addAttributes("code", "class")
            .addAttributes("pre", "class")
            .addAttributes("span", "class")
            .addAttributes("div", "class")
            .addAttributes("a", "data-reader", "data-repo-path")
            .addAttributes("td", "align")
            .addAttributes("th", "align")
            .addAttributes("img", "width", "height", "loading")
            .addProtocols("a", "href", "http", "https", "mailto")
            .addProtocols("img", "src", "http", "https");

    /** Nettoie un fragment HTML ; les URLs relatives sont résolues par rapport à {@code baseUri}. */
    public static Document clean(String html, String baseUri) {
        String cleaned = Jsoup.clean(html, baseUri, SAFELIST, new Document.OutputSettings().prettyPrint(false));
        Document doc = Jsoup.parseBodyFragment(cleaned, baseUri);
        for (Element img : doc.select("img")) img.attr("loading", "lazy");
        for (Element a : doc.select("a[href]")) {
            if (!a.attr("href").startsWith("#")) a.attr("rel", "noopener noreferrer");
        }
        return doc;
    }
}
