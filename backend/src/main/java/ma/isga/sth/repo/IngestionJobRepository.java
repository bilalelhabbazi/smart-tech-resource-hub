package ma.isga.sth.repo;

import ma.isga.sth.domain.IngestionJob;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IngestionJobRepository extends JpaRepository<IngestionJob, Long> {
    @EntityGraph(attributePaths = {"source"})
    Page<IngestionJob> findAllByOrderByStartedAtDesc(Pageable pageable);
}
