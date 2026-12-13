package devintel.service.impl;

import static org.junit.jupiter.api.Assertions.*;

import devintel.exception.Problem;
import devintel.service.*;
import devintel.util.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ChatRobustnessTest {
  @ParameterizedTest
  @ValueSource(
      strings = {
        "",
        "No citation",
        "Guess [0]",
        "Wrong [3]",
        "Wrong [9999999999999999999999]",
        "Valid [1]\nAn unsupported claim",
        "Valid [1] and invalid [5]"
      })
  void rejectsUncitedAndUnavailableReferences(String draft) {
    assertThrows(Problem.class, () -> ProjectChatImpl.checkedInterpretation(draft, 2));
  }

  @Test
  void acceptsMultipleGroundedLines() {
    String text = "Checks input [1]\n\nDelegates [1] [2]";
    assertEquals("Model interpretation\n" + text, ProjectChatImpl.checkedInterpretation(text, 2));
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "Which service is healthy?",
        "Which checks are running?",
        "Which services are up?"
      })
  void healthQuestionsExcludeUnrelatedFailures(String question) {
    assertEquals(ChatRoute.INCIDENT, ChatRoute.choose(question, List.of(), true));
    String answer = new IncidentMonitor(new HealthEndpoints("")).report(question);
    assertTrue(answer.contains("Catalog"));
    assertFalse(answer.contains("Payment"));
    assertFalse(answer.contains("Root cause"));
  }

  @Test
  void catalogIsNotARequestForLogs() {
    var monitor = new IncidentMonitor(new HealthEndpoints(""));
    assertFalse(monitor.report("Is Catalog up?").contains("Recent events"));
    assertTrue(monitor.report("Catalog logs").contains("Recent events"));
    assertFalse(monitor.report("Which services failed?").contains("Catalog"));
    monitor.run(false);
    assertTrue(monitor.report("Which services failed?").contains("All checks passed"));
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "Show it",
        "Give me rows from this table",
        "Explain this repo",
        "Where is rm_asset_master used?",
        "General: how does it work?"
      })
  void newTopicsLeaveBuildGuide(String question) {
    assertFalse(BuildGuide.matches(question, true));
  }

  @Test
  void explainSelectRequestsAPreview() {
    String question = "Explain SELECT * FROM inventory.rm_asset_master";
    assertEquals(ChatRoute.PROJECT, ChatRoute.choose(question, List.of(), false));
    assertEquals(question, ChatIntent.parse(question).data());
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "Which model does DevIntel use?",
        "Which database does DevIntel use?",
        "What is your tech stack?"
      })
  void specificAnswersAreShortAndCited(String question) {
    var answer = new BuildGuide(new JavaAnalyzer(), "qwen").answer(question);
    assertFalse(answer.evidence().isEmpty());
    assertTrue(answer.answer().length() < 300);
  }

  @Test
  void separatesImplementationFromActualCalls() {
    var units =
        new JavaAnalyzer()
            .parse(
                java.util.Map.of(
                    "Orders.java",
                    """
                    @RestController class Orders {
                      OrderService service;
                      @PostMapping("/orders") void create(){service.save();}
                    }
                    interface OrderService {void save();}
                    class OrderServiceImpl implements OrderService {
                      OrderRepository orders;
                      public void save(){ orders.save(); }
                    }
                    """));
    var entry =
        units.stream().filter(u -> u.symbol.equals("Orders.create")).findFirst().orElseThrow();
    var contract =
        units.stream().filter(u -> u.symbol.equals("OrderService.save")).findFirst().orElseThrow();
    var impl =
        units.stream()
            .filter(u -> u.symbol.equals("OrderServiceImpl.save"))
            .findFirst()
            .orElseThrow();
    assertTrue(SourceFlow.directlyCalls(entry, contract.symbol));
    assertFalse(SourceFlow.directlyCalls(impl, contract.symbol));
    String answer = SourceFlow.controller(List.of(entry, contract, impl));
    assertTrue(answer.contains("OrderService.save [2]"));
    assertTrue(answer.contains("Possible implementation · OrderServiceImpl.save [3]"));
    assertTrue(answer.contains("OrderRepository.save"));
  }
}
