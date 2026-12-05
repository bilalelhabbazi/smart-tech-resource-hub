package ma.isga.sth.repo;

import ma.isga.sth.domain.Enums;
import ma.isga.sth.domain.RecommendationConfig;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RecommendationConfigRepository extends JpaRepository<RecommendationConfig, Enums.RecoSlot> {
}
