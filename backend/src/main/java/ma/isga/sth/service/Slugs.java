package ma.isga.sth.service;

import java.net.URI;
import java.text.Normalizer;
import java.util.Locale;

public final class Slugs {
    private Slugs() {}

    public static String slugify(String input) {
        String n = Normalizer.normalize(input == null ? "" : input, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replace("#", "sharp").replace("+", "plus").replace("&", "and")
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-|-$)", "");
        return n.isEmpty() ? "x" : n;
    }

    private static final java.util.regex.Pattern YT = java.util.regex.Pattern.compile(
            "^https?://(?:www\\.|m\\.)?(?:youtube\\.com/(?:watch\\?(?:.*&)?v=|embed/|shorts/|live/)|youtube-nocookie\\.com/embed/|youtu\\.be/)([A-Za-z0-9_-]{11}).*$");

    /** Identifiant d'une vidéo YouTube (11 caractères) à partir d'une URL watch, youtu.be, embed ou shorts. */
    public static String youtubeId(String url) {
        if (url == null) return null;
        var m = YT.matcher(url.trim());
        return m.matches() ? m.group(1) : null;
    }

    /**
     * Normalise une URL pour la détection de doublons : https, hôte en minuscules, sans fragment,
     * sans paramètres de suivi (utm_*), sans slash final.
     */
    public static String canonicalUrl(String raw) {
        if (raw == null) return null;
        String s = raw.trim();
        try {
            URI u = URI.create(s);
            if (u.getScheme() == null || u.getHost() == null) return s;
            String scheme = u.getScheme().toLowerCase(Locale.ROOT).equals("http") ? "https" : u.getScheme().toLowerCase(Locale.ROOT);
            String host = u.getHost().toLowerCase(Locale.ROOT);
            if (host.startsWith("www.") && !host.equals("www.youtube.com")) host = host.substring(4);
            if (host.equals("youtube.com")) host = "www.youtube.com";
            String path = u.getRawPath() == null ? "" : u.getRawPath();
            if (path.length() > 1 && path.endsWith("/")) path = path.substring(0, path.length() - 1);
            String query = u.getRawQuery();
            if (query != null) {
                StringBuilder kept = new StringBuilder();
                for (String part : query.split("&")) {
                    if (part.startsWith("utm_") || part.startsWith("ref=") || part.isBlank()) continue;
                    if (!kept.isEmpty()) kept.append('&');
                    kept.append(part);
                }
                query = kept.isEmpty() ? null : kept.toString();
            }
            int port = u.getPort();
            return scheme + "://" + host + (port > 0 && port != 443 && port != 80 ? ":" + port : "") + path
                    + (query != null ? "?" + query : "");
        } catch (IllegalArgumentException e) {
            return s;
        }
    }
}
