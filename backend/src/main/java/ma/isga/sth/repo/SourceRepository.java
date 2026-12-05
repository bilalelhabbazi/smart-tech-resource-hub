package ma.isga.sth.repo;

import ma.isga.sth.domain.Source;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SourceRepository extends JpaRepository<Source, Long> {
    Optional<Source> findByNameIgnoreCase(String name);
    List<Source> findByKindAndEnabledTrue(String kind);
}
