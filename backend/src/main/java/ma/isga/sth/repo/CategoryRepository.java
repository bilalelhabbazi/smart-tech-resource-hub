package ma.isga.sth.repo;

import ma.isga.sth.domain.Category;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CategoryRepository extends JpaRepository<Category, Long> {
    Optional<Category> findByNameIgnoreCase(String name);
    Optional<Category> findBySlug(String slug);

    @org.springframework.data.jpa.repository.Query("select c from Category c left join fetch c.domain")
    java.util.List<ma.isga.sth.domain.Category> findAllWithDomain();
}
