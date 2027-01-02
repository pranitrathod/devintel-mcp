package devintel.repository;

import devintel.entity.SourceUnit;
import java.util.List;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/** Deliberately omit unscoped findAll and deleteAll operations. */
public interface SourceRepository extends Repository<SourceUnit, Long> {
  List<SourceUnit> findByOwnerOrderById(String owner);

  List<SourceUnit> findByOwnerAndPathOrderByFirstLineAscIdAsc(String owner, String path);

  @Query("select coalesce(max(u.id),0) from SourceUnit u where u.owner = :owner")
  long revision(String owner);

  @Modifying
  @Query("delete from SourceUnit u where u.owner = :owner")
  void deleteIndex(String owner);

  <S extends SourceUnit> List<S> saveAll(Iterable<S> units);
}
