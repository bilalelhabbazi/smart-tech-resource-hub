package ma.isga.sth.repo;

import ma.isga.sth.domain.ModelEvaluation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ModelEvaluationRepository extends JpaRepository<ModelEvaluation, Long> {
    List<ModelEvaluation> findByModelVersionIdOrderByKAsc(Long modelVersionId);

    Optional<ModelEvaluation> findFirstByModelVersionIdAndK(Long modelVersionId, int k);
}
