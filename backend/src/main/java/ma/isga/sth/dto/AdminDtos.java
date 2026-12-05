package ma.isga.sth.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class AdminDtos {
    private AdminDtos() {}

    public record KeyCount(String key, long count) {}

    public record DailyPoint(String day, Map<String, Long> counts) {}

    public record CtrRow(String slot, String model, String version, long lists, long items, long clicks,
                         double ctr, Double avgLatencyMs, long fallbacks) {}

    public record DataQuality(long missingDescription, long withoutTechnology, long toVerifyLicense,
                              long unavailable, long pendingReview) {}

    public record VideoStats(double watchMinutes30d, long sessions30d, long viewers30d, double completionRate,
                             double avgWatchedRatio, long pauses30d, long seeks30d, List<KeyCount> topVideosMinutes) {}

    public record Dashboard(
            long users, long newUsers7d, long activeUsers7d, long activeUsers30d,
            long resources, long activeResources, long searches7d, long zeroResultSearches7d,
            List<KeyCount> eventsByType30d, List<DailyPoint> daily30d, List<KeyCount> topSearches,
            List<KeyCount> topResources, List<CtrRow> recoCtr, List<KeyCount> resourcesByType,
            List<KeyCount> resourcesByStatus, List<KeyCount> licenseStatus, DataQuality quality,
            VideoStats video, Instant generatedAt) {}

    public record AdminUserDto(Long id, String email, String displayName, String role, boolean enabled,
                               Instant createdAt, Instant lastLoginAt) {}

    public record UserUpdate(String role, Boolean enabled) {}

    public record JobDto(Long id, String source, String kind, String status, boolean dryRun, Instant startedAt,
                         Instant finishedAt, int found, int created, int updated, int duplicates, int failed,
                         String log, String triggeredBy) {}

    public record AuditDto(Long id, String actor, String action, String target, String details, Instant createdAt) {}
}
