package devintel;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import devintel.dto.request.QueryPlan;
import devintel.dto.response.Catalog;
import devintel.dto.response.Catalog.*;
import devintel.exception.Problem;
import devintel.validation.SqlCompiler;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SqlCompilerTest {
  final SqlCompiler compiler = new SqlCompiler();
  final ObjectMapper mapper = new ObjectMapper();
  final Table asset =
      new Table(
          "TABLE",
          Map.of("id", "int8", "name", "text", "created", "date"),
          List.of("id"),
          List.of());
  final Table instance = new Table("TABLE", Map.of("asset", "int8"), List.of(), List.of());
  final Link fk = new Link("instance", "asset", "asset", "id");
  final Catalog schema =
      new Catalog("inventory", Map.of("asset", asset, "instance", instance), List.of(fk));

  QueryPlan plan(String json) throws Exception {
    return mapper.readValue(json, QueryPlan.class);
  }

  @Test
  void bindsValuesAndCapsRows() throws Exception {
    var result =
        compiler.compile(
            schema,
            plan(
                """
{"tables":["asset"],"filters":[{"column":"name","value":"x' or true --"}],"limit":999}
"""));
    assertFalse(result.sql().contains("true"));
    assertTrue(result.sql().contains("LIMIT 100"));
    assertEquals("x' or true --", result.parameters().get("p0"));
  }

  @Test
  void usesOnlyDiscoveredForeignKeys() throws Exception {
    var q =
        plan(
            """
{"tables":["asset","instance"],"joinType":"LEFT","filters":[{"column":"created","operator":">=","value":"2026-01-02"}],"offset":10}
""");
    var result = compiler.compile(schema, q);
    assertTrue(result.sql().contains("LEFT JOIN"));
    assertInstanceOf(java.time.LocalDate.class, result.parameters().get("p0"));
    assertThrows(
        Problem.class,
        () -> compiler.compile(new Catalog("inventory", schema.tables(), List.of()), q));
    assertThrows(
        Problem.class,
        () -> compiler.compile(new Catalog("inventory", schema.tables(), List.of(fk, fk)), q));
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "{\"tables\":[\"unknown\"]}",
        "{\"tables\":[\"asset\"],\"columns\":[\"missing\"]}",
        "{\"tables\":[\"asset\"],\"aggregate\":\"pg_sleep\"}",
        "{\"tables\":[\"asset\"],\"orderBy\":\"id; DROP TABLE asset\"}",
        "{\"tables\":[\"asset\"],\"filters\":[{\"column\":\"id\",\"operator\":\"= 1 OR TRUE"
            + " --\",\"value\":1}]}"
      })
  void rejectsUnsafePlans(String json) throws Exception {
    var q = plan(json);
    assertThrows(Problem.class, () -> compiler.compile(schema, q));
  }
}
