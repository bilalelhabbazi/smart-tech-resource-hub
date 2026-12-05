package ma.isga.sth.repo;

import ma.isga.sth.domain.Enums;
import ma.isga.sth.domain.ModelVersion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ModelVersionRepository extends JpaRepository<ModelVersion, Long> {
    List<ModelVersion> findAllByOrderByTrainedAtDesc();

    List<ModelVersion> findByStatusOrderByTrainedAtDesc(Enums.ModelStatus status);

    Optional<ModelVersion> findByModelNameAndVersion(String modelName, String version);

    Optional<ModelVersion> findFirstByModelNameAndStatusOrderByTrainedAtDesc(String modelName, Enums.ModelStatus status);

    Optional<ModelVersion> findFirstByModelNameAndIsDefaultTrue(String modelName);

    List<ModelVersion> findByModelNameAndIsDefaultTrue(String modelName);
}
