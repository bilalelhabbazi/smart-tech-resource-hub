package ma.isga.sth.service;

import ma.isga.sth.config.CacheConfig;
import ma.isga.sth.domain.Enums;
import ma.isga.sth.dto.AdminDtos.*;
import ma.isga.sth.repo.*;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

/** Tableau de bord administrateur (§2). */
@Service
public class StatsService {
    private final UserRepository users;
    private final ResourceRepository resources;
    private final UserEventRepository events;
    private final SearchLogRepository searches;
    private final RecommendationImpressionRepository impressions;
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;

    public StatsService(UserRepository users, ResourceRepository resources, UserEventRepository events,
                        SearchLogRepository searches, RecommendationImpressionRepository impressions,
                        org.springframework.jdbc.core.JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        this.users = users;
        this.resources = resources;
        this.events = events;
        this.searches = searches;
        this.impressions = impressions;
    }

    @Cacheable(cacheNames = CacheConfig.STATS, key = "'dashboard'")
    @Transactional(readOnly = true)
    public Dashboard dashboard() {
        Instant now = Instant.now();
        Instant d7 = now.minus(7, ChronoUnit.DAYS);
        Instant d30 = now.minus(30, ChronoUnit.DAYS);

        Map<String, Map<String, Long>> daily = new TreeMap<>();
        for (Object[] row : events.dailyByType(d30)) {
            daily.computeIfAbsent((String) row[0], k -> new TreeMap<>()).put((String) row[1], ((Number) row[2]).longValue());
        }
        List<DailyPoint> dailyPoints = daily.entrySet().stream().map(e -> new DailyPoint(e.getKey(), e.getValue())).toList();

        Map<Long, Long> topViewed = new LinkedHashMap<>();
        for (Object[] row : events.mostViewedSince(d30, 10)) topViewed.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
        Map<Long, String> titles = new HashMap<>();
        resources.findAllById(topViewed.keySet()).forEach(r -> titles.put(r.getId(), r.getTitle()));
        List<KeyCount> topResources = topViewed.entrySet().stream()
                .map(e -> new KeyCount(titles.getOrDefault(e.getKey(), "#" + e.getKey()), e.getValue())).toList();

        List<CtrRow> ctr = impressions.ctrBySlotAndModel(d30).stream().map(r -> {
            long items = r[4] == null ? 0 : ((Number) r[4]).longValue();
            long clicks = r[5] == null ? 0 : ((Number) r[5]).longValue();
            return new CtrRow((String) r[0], (String) r[1], (String) r[2], ((Number) r[3]).longValue(), items, clicks,
                    items == 0 ? 0 : Math.round(10000.0 * clicks / items) / 10000.0,
                    r[6] == null ? null : ((Number) r[6]).doubleValue(), r[7] == null ? 0 : ((Number) r[7]).longValue());
        }).toList();

        long licenseToVerify = 0, unavailable = 0, pending = 0;
        for (Object[] r : resources.countByLicenseStatus()) {
            Enums.LicenseStatus s = (Enums.LicenseStatus) r[0];
            if (s == Enums.LicenseStatus.TO_VERIFY || s == Enums.LicenseStatus.UNKNOWN) licenseToVerify += ((Number) r[1]).longValue();
        }
        for (Object[] r : resources.countByStatusGrouped()) {
            Enums.ResourceStatus s = (Enums.ResourceStatus) r[0];
            if (s == Enums.ResourceStatus.UNAVAILABLE) unavailable = ((Number) r[1]).longValue();
            if (s == Enums.ResourceStatus.PENDING_REVIEW || s == Enums.ResourceStatus.TO_VERIFY) pending += ((Number) r[1]).longValue();
        }

        return new Dashboard(
                users.count(), users.countCreatedSince(d7), events.countActiveUsersSince(d7), events.countActiveUsersSince(d30),
                resources.count(), resources.countByStatus(Enums.ResourceStatus.ACTIVE),
                searches.countByCreatedAtAfter(d7), searches.countZeroResultSince(d7),
                toKeyCounts(events.countByTypeSince(d30)), dailyPoints,
                searches.topQueries(d30, PageRequest.of(0, 10)).stream()
                        .map(r -> new KeyCount((String) r[0], ((Number) r[1]).longValue())).toList(),
                topResources, ctr, toKeyCounts(resources.countByType()), toKeyCounts(resources.countByStatusGrouped()),
                toKeyCounts(resources.countByLicenseStatus()),
                new DataQuality(resources.countMissingDescription(), resources.countWithoutTechnology(), licenseToVerify,
                        unavailable, pending),
                videoStats(d30), now);
    }

    /** Visionnage réel mesuré par le lecteur intégré (séances agrégées). */
    private VideoStats videoStats(Instant since) {
        var ts = java.sql.Timestamp.from(since);
        var row = jdbc.queryForMap("""
                select coalesce(sum(watched_seconds), 0) / 60.0 as minutes, count(*) as sessions,
                       count(distinct coalesce(cast(user_id as varchar), session_id)) as viewers,
                       coalesce(avg(case when completed then 1.0 else 0.0 end), 0) as completion,
                       coalesce(avg(case when duration > 0 then least(max_position / duration, 1) end), 0) as ratio,
                       coalesce(sum(pause_count), 0) as pauses, coalesce(sum(seek_count), 0) as seeks
                from video_watch_sessions where updated_at >= ?""", ts);
        List<KeyCount> top = jdbc.query("""
                select r.title, round(sum(v.watched_seconds) / 60.0) as minutes
                from video_watch_sessions v join resources r on r.id = v.resource_id
                where v.updated_at >= ? group by r.title order by 2 desc limit 10""",
                (rs, n) -> new KeyCount(rs.getString(1), rs.getLong(2)), ts);
        return new VideoStats(Math.round(((Number) row.get("minutes")).doubleValue() * 10) / 10.0,
                ((Number) row.get("sessions")).longValue(), ((Number) row.get("viewers")).longValue(),
                ((Number) row.get("completion")).doubleValue(), ((Number) row.get("ratio")).doubleValue(),
                ((Number) row.get("pauses")).longValue(), ((Number) row.get("seeks")).longValue(), top);
    }

    private static List<KeyCount> toKeyCounts(List<Object[]> rows) {
        return rows.stream().map(r -> new KeyCount(String.valueOf(r[0]), ((Number) r[1]).longValue()))
                .sorted(Comparator.comparingLong(KeyCount::count).reversed()).toList();
    }
}
