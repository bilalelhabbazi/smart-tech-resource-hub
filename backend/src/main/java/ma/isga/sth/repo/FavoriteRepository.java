package ma.isga.sth.repo;

import ma.isga.sth.domain.Favorite;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface FavoriteRepository extends JpaRepository<Favorite, Long> {
    Optional<Favorite> findByUserIdAndResourceId(Long userId, Long resourceId);

    boolean existsByUserIdAndResourceId(Long userId, Long resourceId);

    @EntityGraph(attributePaths = {"resource", "resource.category", "resource.technologies"})
    Page<Favorite> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);

    @Query("select f.resource.id from Favorite f where f.userId = :userId")
    List<Long> findResourceIdsByUserId(Long userId);

    long countByResourceId(Long resourceId);

    void deleteByUserId(Long userId);
}
