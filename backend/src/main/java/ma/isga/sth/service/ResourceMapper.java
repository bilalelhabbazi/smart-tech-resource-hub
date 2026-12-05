package ma.isga.sth.service;

import ma.isga.sth.domain.Resource;
import ma.isga.sth.domain.Technology;
import ma.isga.sth.dto.ResourceDtos.ResourceCard;
import ma.isga.sth.dto.ResourceDtos.ResourceDetail;

import java.util.Comparator;
import java.util.List;

public final class ResourceMapper {
    private ResourceMapper() {}

    public static ResourceCard toCard(Resource r) {
        return new ResourceCard(r.getId(), r.getTitle(), truncate(r.getDescription(), 280), r.openUrl(),
                r.getThumbnailUrl(), r.getResourceType(), r.getCategory() != null ? r.getCategory().getName() : null,
                r.getLevel(), r.getLanguage(), r.getEstimatedDuration(), r.getPublisher(), techNames(r),
                r.getSource() != null ? r.getSource().getName() : null, r.getLicenseStatus(), r.getStatus(), r.getEmbedUrl());
    }

    public static ResourceDetail toDetail(Resource r, Double avgRating, long ratingsCount, long favoritesCount) {
        return new ResourceDetail(r.getId(), r.getTitle(), r.getDescription(), r.openUrl(), r.getEmbedUrl(),
                r.getThumbnailUrl(), r.getResourceType(),
                r.getCategory() != null ? r.getCategory().getName() : null,
                r.getCategory() != null ? r.getCategory().getId() : null,
                r.getLevel(), r.getLanguage(), r.getEstimatedDuration(), r.getAuthor(), r.getPublisher(),
                r.getPublishedAt(), r.getLicense(), r.getLicenseStatus(), r.getAttribution(), r.getUsageNotes(),
                techNames(r), r.getTags().stream().sorted().toList(),
                r.getSource() != null ? r.getSource().getName() : null, r.getExternalId(), r.getStatus(),
                r.getCollectedAt(), r.getLastCheckedAt(),
                avgRating == null ? null : Math.round(avgRating * 10) / 10.0, ratingsCount, favoritesCount);
    }

    private static List<String> techNames(Resource r) {
        return r.getTechnologies().stream().map(Technology::getName).sorted(Comparator.naturalOrder()).toList();
    }

    private static String truncate(String s, int max) {
        if (s == null || s.length() <= max) return s;
        return s.substring(0, max - 1).trim() + "…";
    }
}
