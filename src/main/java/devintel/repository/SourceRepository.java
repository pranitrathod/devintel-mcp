package devintel.repository;

import devintel.entity.SourceUnit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface SourceRepository extends JpaRepository<SourceUnit, Long> {
  @Query("select coalesce(max(u.id),0) from SourceUnit u")
  long revision();
}
