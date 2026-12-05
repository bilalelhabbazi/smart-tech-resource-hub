package ma.isga.sth.repo;

import ma.isga.sth.domain.Domain;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DomainRepository extends JpaRepository<Domain, Long> {
    List<Domain> findAllByOrderByPositionAsc();
    Optional<Domain> findBySlug(String slug);
}
