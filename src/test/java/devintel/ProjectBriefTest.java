package devintel;

import static org.junit.jupiter.api.Assertions.*;

import devintel.util.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class ProjectBriefTest {
  private final JavaAnalyzer analyzer = new JavaAnalyzer();

  @Test
  void asksForPurposeWithoutQueryingData() {
    for (String q :
        List.of(
            "explain me this project in simple words",
            "Explain this repo to me",
            "What is this repository about?",
            "Can you explain the imported project in plain English?",
            "Give me a summary of this codebase",
            "What problem does this app solve?",
            "How does this project work?")) {
      assertEquals(ChatRoute.PROJECT, ChatRoute.choose(q, List.of(), false), q);
      assertTrue(ChatIntent.parse(q).overview(), q);
      assertNull(ChatIntent.parse(q).data(), q);
    }
    assertFalse(ChatIntent.parse("How does this project handle retries?").overview());
    assertFalse(ChatIntent.parse("Explain this project’s payment API").overview());
    assertNotNull(ChatIntent.parse("Explain me this project and show rows from orders").data());
  }

  @Test
  void derivesTheResourceFromTheRequestAndKeepsCitations() {
    var units =
        analyzer.parse(
            Map.of(
                "Shop.java",
                """
                @SpringBootApplication class ShopApplication {}
                @RestController class PortalController {
                  @PostMapping("/orders") void create(CreateOrderRequest input) {}
                  @PatchMapping void approve() {}
                }
                """,
                "src/test/java/Fake.java",
                "class Fake { @PostMapping void create(){} @PostMapping void find(){} @PostMapping"
                    + " void approve(){} }"));
    var project = new ProjectContext(units);
    assertTrue(project.namedOverview("Explain me Shop in simple words"));
    var controller = project.classBrief("What does PortalController do for a user?").orElseThrow();
    assertTrue(controller.text().contains("create an order"));
    assertTrue(project.classBrief("Who calls PortalController.create?").isEmpty());
    var answer = project.brief();
    assertTrue(answer.text().contains("create an order [2] and approve it [3]"), answer.text());
    assertEquals(
        List.of("ShopApplication", "PortalController.create", "PortalController.approve"),
        answer.evidence().stream().map(u -> u.symbol).toList());
    assertFalse(answer.text().contains("portal"));
  }

  @Test
  void explicitClassBeatsUnrelatedWordsAndIncludesItsMethods() {
    var units =
        analyzer.parse(
            Map.of(
                "A.java",
                """
                class UserRepository { User getUser() {return null;} }
                class OrderController { void submit(){ } void cancel(){} }
                """));
    var results =
        new EvidenceSearch().find(units, "What does OrderController do for a user?", null);
    assertEquals("OrderController", results.getFirst().symbol);
    assertTrue(SourceFlow.fallback(results).contains("OrderController.submit"));
    assertTrue(SourceFlow.fallback(results).contains("OrderController.cancel"));
  }
}
