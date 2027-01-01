package devintel;

import static org.junit.jupiter.api.Assertions.*;

import devintel.util.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class RequestFlowTest {
  private final JavaAnalyzer analyzer = new JavaAnalyzer();
  private static final String SOURCE =
      """
      @RestController @RequestMapping("/api/orders") class OrderController {
        OrderService service;
        @PostMapping void create(){service.create();}
        @PostMapping("/payment") void createPayment(){service.pay();}
      }
      interface OrderService { void create(); void pay(); }
      @Service class Orders implements OrderService {
        OrderRepository orders;
        public void create(){validate(); orders.save();}
        void validate(){ validate(); }
        public void pay(){}
      }
      class Another { void create(){} }
      """;

  @Test
  void followsOneOperationAndStopsOnCycles() {
    var project = new ProjectContext(analyzer.parse(Map.of("Shop.java", SOURCE)));
    for (String prompt :
        List.of(
            "Explain the complete order creation flow",
            "How is an order created?",
            "Walk me through OrderController.create",
            "Trace the main project flow")) {
      var path = project.flow(prompt);
      assertEquals(
          List.of(
              "OrderController.create", "OrderService.create", "Orders.create", "Orders.validate"),
          path.stream().map(u -> u.symbol).toList(),
          prompt);
      assertTrue(SourceFlow.controller(path).contains("OrderRepository.save"));
    }
    assertTrue(project.flow("Trace a shipment").isEmpty());
    assertTrue(project.flow("Who calls OrderController.create?").isEmpty());
  }

  @Test
  void prefersTheControllerWhoseWholeNameMatchesTheRequest() {
    var additional =
        """
        @RestController class SupportOrderController {
          @PostMapping void create(){ }
        }
        """;
    var project = new ProjectContext(analyzer.parse(Map.of("Shop.java", SOURCE + additional)));
    assertEquals(
        "OrderController.create", project.flow("Explain order creation").getFirst().symbol);
    assertEquals(
        "SupportOrderController.create",
        project.flow("Explain support order creation").getFirst().symbol);

    var twoSpecialists = additional + additional.replace("SupportOrder", "BulkOrder");
    var ambiguous = new ProjectContext(analyzer.parse(Map.of("Orders.java", twoSpecialists)));
    assertTrue(ambiguous.flow("Explain order creation").isEmpty());
  }

  @Test
  void doesNotPickBetweenTwoImplementations() {
    var project =
        new ProjectContext(
            analyzer.parse(
                Map.of(
                    "Shop.java",
                    SOURCE + "class Legacy implements OrderService { public void create(){} }")));
    assertEquals(2, project.flow("Explain order creation").size());
  }

  @Test
  void separatesTheActorFromTheTarget() {
    var units =
        analyzer.parse(
            Map.of(
                "Tasks.java",
                """
                @RestController class TaskController {
                  TaskService service;
                  @PatchMapping void assign(@RequestHeader("X-Actor") Long actorId, Long targetId){
                    service.assign(targetId, actorId);
                  }
                }
                class TaskService {
                  void assign(Long targetId, Long actorId) {
                    User recipient = find(targetId);
                    if(recipient.getRole()!=Role.MEMBER)throw new IllegalArgumentException();
                    publish("TASK_ASSIGNED", targetId, actorId);
                  }
                }
                """));
    var project = new ProjectContext(units);
    String question = "Why does TaskController.assign use X-Actor?";
    var path = project.flow(question);
    String answer = SourceFlow.header(question, path);
    assertTrue(
        answer.contains("actorId")
            && answer.contains("TASK_ASSIGNED")
            && answer.contains("recipient"),
        answer);
    assertFalse(answer.contains("permission"));
    assertEquals("", SourceFlow.header("What is X-Other?", path));
  }
}
