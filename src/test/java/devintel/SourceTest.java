package devintel;

import static org.junit.jupiter.api.Assertions.*;

import devintel.exception.Problem;
import devintel.util.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class SourceTest {
  @Test
  void tracesAcrossInterfaceToNativeQuery() {
    var files = new ProjectReader("src/test/java/devintel").load("example");
    var units = new JavaAnalyzer().parse(files);
    var matches = new EvidenceSearch().find(units, "getOrder", null);
    var lookup =
        matches.stream().filter(u -> u.symbol.equals("OrderDao.lookup")).findFirst().orElseThrow();
    assertTrue(lookup.body.contains("inventory.rm_asset_master"));
    assertTrue(
        files.get(lookup.path).lines().toList().get(lookup.firstLine - 1).contains("lookup"));
  }

  @Test
  void linksJpaRepositoryToEntity() {
    var units =
        new JavaAnalyzer()
            .parse(
                Map.of(
                    "Example.java",
                    """
@Entity @Table(name="books") class Book { @Column(name="title") String title; }
interface Books extends JpaRepository<Book,Long> {
@Query("select b from Book b") List<Book> findBooks();
}
class Library { Books repository; void register(Book book){repository.save(book);} }
"""));
    var matches = new EvidenceSearch().find(units, "register", null);
    assertTrue(matches.stream().anyMatch(u -> u.symbol.equals("Book") && u.body.contains("books")));
    assertTrue(
        units.stream()
            .anyMatch(u -> u.symbol.equals("Books.findBooks") && u.body.contains("select b")));
  }

  @Test
  void restrictsImportRoot() {
    assertThrows(Problem.class, () -> new ProjectReader("src").load(".."));
  }

  @Test
  void tableSearchIgnoresOrdinaryProse() {
    var units =
        new JavaAnalyzer()
            .parse(
                Map.of(
                    "Report.java",
                    """
                    class Report {
                    String message(){return "Read from memory";}
                    String query(){return "select id from accounts";}
                    }
                    """));
    var hits = new EvidenceSearch().find(units, "Which tables are used?", null);
    assertEquals("Report.query", hits.getFirst().symbol);
    assertTrue(hits.getFirst().facts.contains("from accounts"));
  }
}
