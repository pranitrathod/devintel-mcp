package devintel;

import static org.junit.jupiter.api.Assertions.*;

import devintel.exception.Problem;
import devintel.util.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class RetrievalTest {
  private final JavaAnalyzer analyzer = new JavaAnalyzer();

  @Test
  void entityNamesAndUpsertColumnsAreNotTables() {
    var units =
        analyzer.parse(
            Map.of(
                "Store.java",
                """
@Table(name="requests") class Request {}
interface Store {
  @org.springframework.data.jpa.repository.Query("select r from Request r")
  Request load();
  @Query(nativeQuery=true,value="select id from payments") long lookup();
}
class Writer {
  void save(){ execute("insert into orders(id) values (?) on duplicate key update customer_id=customer_id"); }
  void change(){ execute("update products set active=true"); }
}
"""));
    assertEquals(
        Set.of("requests", "payments", "orders", "products"), new ProjectContext(units).tables());
  }

  @Test
  void wrongClassCannotBorrowARealMethod() {
    var units = analyzer.parse(Map.of("A.java", "class PaymentService { void process(){} }"));
    assertThrows(
        Problem.class,
        () -> new EvidenceSearch().find(units, "Explain UnknownController.process", null));
    assertEquals(
        "PaymentService.process",
        new EvidenceSearch().find(units, "Explain PaymentService.process", null).getFirst().symbol);
  }

  @Test
  void distinguishAnOverviewFromASpecificQuestion() {
    var units =
        analyzer.parse(
            Map.of(
                "App.java",
                """
@SpringBootApplication class SupportApplication {}
@RestController class Cases { CaseService service; @PostMapping void create(){service.save();} }
@Service class CaseService { void save(){} }
@Entity class Account {}
"""));
    var project = new ProjectContext(units);
    assertTrue(project.namedOverview("What does Support do?"));
    assertFalse(project.namedOverview("How does Support save an account?"));
    var overview = project.overview().text();
    assertTrue(overview.contains("HTTP controllers (1)  Cases"), overview);
    assertTrue(overview.contains("JPA entities (1)  Account"));
    assertTrue(overview.contains("calls CaseService.save"));
  }

  @Test
  void preserveConditionalEarlyReturn() {
    var units =
        analyzer.parse(
            Map.of(
                "A.java",
                """
                class PaymentService {
                  int retry(){
                    if(found){
                      if(changed) throw new Conflict();
                      return existing;
                    }
                    return insert();
                  }
                }
                """));
    var facts =
        units.stream()
            .filter(u -> u.symbol.equals("PaymentService.retry"))
            .findFirst()
            .orElseThrow()
            .facts;
    assertTrue(facts.contains("\nDecision trace\n"), facts);
    assertTrue(
        facts.contains(
            "    L4  If (changed)\n        L4  Throw new Conflict()\n    L5  Return existing"),
        facts);
    assertTrue(facts.contains("\nL7  Return insert()"), facts);
  }
}
