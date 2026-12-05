package ma.isga.sth.repo;

import ma.isga.sth.domain.UserEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface UserEventRepository extends JpaRepository<UserEvent, Long> {
    boolean existsByEventId(UUID eventId);

    Page<UserEvent> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);

    @Query("select distinct e.resourceId from UserEvent e where e.userId = :userId and e.resourceId is not null and e.createdAt >= :since and e.eventType in :types")
    List<Long> recentlySeen(Long userId, Instant since, Collection<ma.isga.sth.domain.Enums.EventType> types);

    @Query("select count(distinct e.userId) from UserEvent e where e.createdAt >= :since and e.userId is not null")
    long countActiveUsersSince(Instant since);

    @Query("select e.eventType, count(e) from UserEvent e where e.createdAt >= :since group by e.eventType")
    List<Object[]> countByTypeSince(Instant since);

    @Query(value = """
            select to_char(date_trunc('day', created_at), 'YYYY-MM-DD') as d, event_type, count(*)
            from user_events where created_at >= :since
            group by 1, 2 order by 1
            """, nativeQuery = true)
    List<Object[]> dailyByType(Instant since);

    @Query("select count(e) from UserEvent e where e.eventType not in :excluded")
    long countInteractions(Collection<ma.isga.sth.domain.Enums.EventType> excluded);

    @Query("select count(distinct e.userId) from UserEvent e where e.userId is not null")
    long countDistinctUsers();

    /** Popularité pondérée (repli local quand le service ML est indisponible). */
    @Query(value = """
            select e.resource_id, sum(case e.event_type
                    when 'FAVORITE' then 4 when 'PROGRESS_COMPLETE' then 5 when 'PROGRESS_START' then 3
                    when 'OUTBOUND_CLICK' then 2 when 'RATING' then 2 when 'RECO_CLICK' then 1.5
                    when 'VIEW' then 1 when 'CLICK' then 1 when 'VIDEO_COMPLETE' then 5
                    when 'VIDEO_PROGRESS' then least(coalesce(e.value, 0) / 60.0, 1)
                    when 'DOC_READ' then 2 * least(coalesce(e.value, 0) / 100.0, 1) else 0 end) as score
            from user_events e join resources r on r.id = e.resource_id
            where e.created_at >= :since and r.status = 'ACTIVE'
            group by e.resource_id order by score desc limit :limit
            """, nativeQuery = true)
    List<Object[]> popularSince(Instant since, int limit);

    @Query(value = """
            select resource_id, count(*) from user_events
            where created_at >= :since and resource_id is not null
              and event_type in ('VIEW','OUTBOUND_CLICK','RECO_CLICK','CLICK','VIDEO_PLAY')
            group by resource_id order by 2 desc limit :limit
            """, nativeQuery = true)
    List<Object[]> mostViewedSince(Instant since, int limit);

    @Modifying
    @Query("delete from UserEvent e where e.userId = :userId")
    int deleteByUserId(Long userId);

    @Modifying
    @Query("delete from UserEvent e where e.createdAt < :before")
    int deleteOlderThan(Instant before);
}
