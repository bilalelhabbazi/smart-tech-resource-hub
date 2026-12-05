package ma.isga.sth.repo;

import ma.isga.sth.domain.RecommendationClick;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface RecommendationClickRepository extends JpaRepository<RecommendationClick, Long> {
    boolean existsByRequestIdAndResourceId(UUID requestId, Long resourceId);
}
