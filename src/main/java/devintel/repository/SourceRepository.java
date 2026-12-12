package devintel.repository;

import devintel.entity.SourceUnit;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SourceRepository extends JpaRepository<SourceUnit, Long> {}
