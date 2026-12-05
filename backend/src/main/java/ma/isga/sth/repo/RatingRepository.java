package ma.isga.sth.repo;

import ma.isga.sth.domain.Rating;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface RatingRepository extends JpaRepository<Rating, Long> {
    Optional<Rating> findByUserIdAndResourceId(Long userId, Long resourceId);

    @EntityGraph(attributePaths = {"user"})
    Page<Rating> findByResourceIdOrderByUpdatedAtDesc(Long resourceId, Pageable pageable);

    @Query("select avg(r.score) from Rating r where r.resourceId = :resourceId")
    Double averageForResource(Long resourceId);

    long countByResourceId(Long resourceId);

    void deleteByUserId(Long userId);
}
