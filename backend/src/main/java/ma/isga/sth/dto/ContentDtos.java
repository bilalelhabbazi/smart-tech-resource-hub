package ma.isga.sth.dto;

import ma.isga.sth.domain.Enums;

import java.time.Instant;
import java.util.List;

/** Contenus affichés dans la plateforme : lecteur de documentation et explorateur de dépôts. */
public final class ContentDtos {
    private ContentDtos() {}

    /** Page lue dans le lecteur intégré (HTML nettoyé par liste blanche, liens absolus). */
    public record ReaderPage(Long resourceId, String url, String title, String html, String siteName, String license,
                             Enums.LicenseStatus licenseStatus, String attribution, boolean readable, String reason,
                             int wordCount, Instant fetchedAt) {}

    public record RepoView(String owner, String repo, String fullName, String description, long stars, long forks,
                           long openIssues, String license, String defaultBranch, List<String> topics, String language,
                           String avatarUrl, String pushedAt, String readmeHtml, String htmlUrl) {}

    public record RepoEntry(String name, String path, String type, long size) {}

    public record RepoContent(String path, String type, List<RepoEntry> entries, String fileName, String html,
                              String text, String language, long size, boolean tooLarge, boolean binary,
                              String imageUrl, String htmlUrl) {}
}
