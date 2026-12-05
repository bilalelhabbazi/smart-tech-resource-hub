package ma.isga.sth.repo;

import ma.isga.sth.domain.SearchLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;

public interface SearchLogRepository extends JpaRepository<SearchLog, Long> {
    @Query("""
            select lower(s.query), count(s) from SearchLog s
            where s.createdAt >= :since and s.query is not null and s.query <> ''
            group by lower(s.query) order by count(s) desc
            """)
    List<Object[]> topQueries(Instant since, org.springframework.data.domain.Pageable pageable);

    @Query("select count(s) from SearchLog s where s.createdAt >= :since and s.resultsCount = 0")
    long countZeroResultSince(Instant since);

    long countByCreatedAtAfter(Instant since);

    @Modifying
    @Query("delete from SearchLog s where s.userId = :userId")
    int deleteByUserId(Long userId);
}
