package devintel.service.impl;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import devintel.ai.LanguageModel;
import devintel.dao.AssetDao;
import devintel.dto.response.Catalog;
import devintel.dto.response.QueryResult;
import devintel.exception.Problem;
import devintel.validation.SqlCompiler;
import devintel.validation.StatementPlan;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SqlServiceTest {
  private final Catalog.Table assets =
      new Catalog.Table(
          "TABLE", Map.of("asset_id", "int8", "status", "text"), List.of("asset_id"), List.of());
  private final Catalog catalog =
      new Catalog("inventory", Map.of("rm_asset_master", assets), List.of());
  private int discoveries;
  private int executions;
  private String modelResponse;

  private final AssetDao database =
      new AssetDao() {
        public Catalog discover() {
          discoveries++;
          return catalog;
        }

        public QueryResult execute(StatementPlan statement) {
          executions++;
          return new QueryResult(
              statement.sql(),
              statement.parameters(),
              statement.explanation(),
              false,
              List.of(),
              0,
              0);
        }
      };

  private final LanguageModel model =
      new LanguageModel() {
        @Override
        public String ask(String instructions, String question) {
          assertNotNull(modelResponse, "This question should work without Ollama");
          return modelResponse;
        }

        @Override
        public Explanation explain(String instructions, String question, int excerptCount) {
          throw new AssertionError("SQL planning should never explain source excerpts");
        }
      };

  private final SqlServiceImpl service =
      new SqlServiceImpl(new QueryPlanner(model, new ObjectMapper()), database, new SqlCompiler());

  @Test
  void explicitJoinUsesTheDeclaredForeignKeyWithoutCallingOllama() {
    var orders =
        new Catalog.Table(
            "TABLE",
            Map.of("order_id", "int8", "customer_id", "int8"),
            List.of("order_id"),
            List.of());
    var customers =
        new Catalog.Table(
            "TABLE",
            Map.of("customer_id", "int8", "name", "text"),
            List.of("customer_id"),
            List.of());
    var tables = Map.of("orders", orders, "customers", customers);
    var link = new Catalog.Link("orders", "customer_id", "customers", "customer_id");
    var schema = new Catalog("sales", tables, List.of(link));
    String question = "Join orders with customers for order_id 42. Show name and orders.order_id";
    var result = service.query(question, schema);
    assertEquals(Map.of("p0", 42L), result.parameters());
    assertTrue(result.sql().contains("INNER JOIN"));
    assertTrue(result.sql().contains("customers__name"));
    assertThrows(
        Problem.class, () -> service.query(question, new Catalog("sales", tables, List.of())));
    assertThrows(
        Problem.class,
        () -> service.query("Join orders with customers for customer_id 42", schema));
    assertEquals(1, executions);
  }

  @Test
  void rejectsWritesBeforeConnecting() {
    assertThrows(Problem.class, () -> service.query("delete from rm_asset_master"));
    assertEquals(0, discoveries);
    assertEquals(0, executions);
  }

  @ParameterizedTest
  @ValueSource(strings = {"Show asset 100245", "Show rm_asset_master where asset_id = 100245"})
  void bindsNumericIdWithoutModel(String question) {
    var result = service.query(question);
    assertEquals(Map.of("p0", 100245L), result.parameters());
    assertEquals(1, executions);
  }

  @Test
  void duplicateSearchUsesGroupAndThreshold() {
    var result = service.query("Find duplicate status in rm_asset_master", catalog);
    assertTrue(result.sql().contains("HAVING COUNT(*) > :threshold"));
    assertEquals(1, result.parameters().get("threshold"));
    assertEquals(0, discoveries);
  }

  @Test
  void explanationsAndDraftsNeverExecute() {
    modelResponse = "Reads the asset records";
    assertTrue(service.query("Explain SELECT * FROM rm_asset_master").preview());
    modelResponse = "{\"preview\":\"SELECT * FROM rm_asset_master;\"}";
    assertTrue(service.query("Suggest a window query").preview());
    assertEquals(0, executions);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "null",
        "bad JSON",
        "{\"preview\":\"DELETE FROM rm_asset_master\"}",
        "{\"tables\":[\"rm_asset_master\"]}",
        "{\"unexpected\":true}",
        "{} {}"
      })
  void rejectsInvalidOrIncompleteModelPlans(String response) {
    modelResponse = response;
    assertThrows(Problem.class, () -> service.query("Which assets where status equals active?"));
    assertEquals(0, executions);
  }

  @Test
  void compilesModelPlanWithBoundTextFilter() {
    modelResponse =
        """
{"tables":["rm_asset_master"],"filters":[{"column":"status","operator":"=","value":"ACTIVE"}]}
""";
    var result = service.query("Which assets where status equals active?");
    assertEquals(Map.of("p0", "ACTIVE"), result.parameters());
    assertEquals(1, executions);
  }
}
