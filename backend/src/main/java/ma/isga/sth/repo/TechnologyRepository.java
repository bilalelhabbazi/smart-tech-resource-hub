package ma.isga.sth.repo;

import ma.isga.sth.domain.Technology;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TechnologyRepository extends JpaRepository<Technology, Long> {
    Optional<Technology> findByNameIgnoreCase(String name);
    Optional<Technology> findBySlug(String slug);
}
