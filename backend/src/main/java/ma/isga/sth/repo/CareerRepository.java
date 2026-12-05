package ma.isga.sth.repo;

import ma.isga.sth.domain.Career;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface CareerRepository extends JpaRepository<Career, Long> {
    @Query("select c from Career c left join fetch c.domain order by c.position")
    List<Career> findAllWithDomain();
}
