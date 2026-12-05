package ma.isga.sth.repo;

import ma.isga.sth.domain.RecommendationConfigHistory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RecommendationConfigHistoryRepository extends JpaRepository<RecommendationConfigHistory, Long> {
    Page<RecommendationConfigHistory> findAllByOrderByChangedAtDesc(Pageable pageable);

    Page<RecommendationConfigHistory> findBySlotOrderByChangedAtDesc(String slot, Pageable pageable);
}
