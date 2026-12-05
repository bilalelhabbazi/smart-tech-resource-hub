package ma.isga.sth.repo;

import ma.isga.sth.domain.Enums;
import ma.isga.sth.domain.ResourceProgress;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ResourceProgressRepository extends JpaRepository<ResourceProgress, Long> {
    Optional<ResourceProgress> findByUserIdAndResourceId(Long userId, Long resourceId);

    @EntityGraph(attributePaths = {"resource", "resource.category", "resource.technologies"})
    List<ResourceProgress> findByUserIdOrderByUpdatedAtDesc(Long userId);

    @EntityGraph(attributePaths = {"resource", "resource.category", "resource.technologies"})
    List<ResourceProgress> findByUserIdAndStatusOrderByUpdatedAtDesc(Long userId, Enums.ProgressStatus status, Pageable pageable);

    void deleteByUserId(Long userId);
}
