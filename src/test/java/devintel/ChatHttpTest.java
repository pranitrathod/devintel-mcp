package devintel;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.*;
import java.net.*;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/** Run with the isolated interview server, seeded assets and demo checks. */
@EnabledIfSystemProperty(named = "interview", matches = "true")
class ChatHttpTest {
  private final ObjectMapper json = new ObjectMapper();
  private final URI endpoint =
      URI.create("http://127.0.0.1:" + Integer.getInteger("interviewPort", 8080) + "/api/chat");

  private HttpClient session() {
    return HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
  }

  private JsonNode ask(HttpClient client, String question, int status) throws Exception {
    var request =
        HttpRequest.newBuilder(endpoint)
            .timeout(Duration.ofSeconds(30))
            .header("Content-Type", "application/json")
            .POST(
                HttpRequest.BodyPublishers.ofString(
                    json.writeValueAsString(Map.of("question", question))))
            .build();
    var result = client.send(request, HttpResponse.BodyHandlers.ofString());
    assertEquals(status, result.statusCode(), question);
    var body = json.readTree(result.body());
    if (status >= 400) {
      assertFalse(body.has("data"));
      assertFalse(body.has("trace"));
      assertFalse(body.path("detail").asText().isBlank());
    }
    return body;
  }

  @Test
  void malformedAndUnsafeRequests() throws Exception {
    try (var client = session()) {
      for (String q : List.of("", "   ", "x".repeat(1001))) ask(client, q, 400);
      for (String q :
          List.of(
              "Code:",
              "General:  ",
              "\u200b",
              "???",
              "DROP TABLE rm_asset_master",
              "Delete from order_master",
              "Show rm_asset_master; select 1",
              "Show rm_asset_master where fake_column = 1",
              "Show no_such_table",
              "Explain MissingDao.lookup",
              "Give me data of this table")) ask(client, q, 422);
      assertEquals(1, ask(client, "Show asset 100245", 200).at("/data/count").asInt());
    }
  }

  @Test
  void staleTableCannotLeakAcrossTopicsOrFailedReads() throws Exception {
    try (var client = session()) {
      for (String topic :
          List.of("Which services failed?", "How was DevIntel built?", "Show missing_table")) {
        ask(client, "Show asset 100245", 200);
        ask(client, topic, topic.contains("missing") ? 422 : 200);
        ask(client, "Give me data of this table", 422);
      }
    }
  }

  @Test
  void concurrentConversationsKeepTheirOwnChecksAndRows() throws Exception {
    try (var pool = Executors.newFixedThreadPool(8)) {
      var tasks = new ArrayList<Callable<Void>>();
      for (int i = 0; i < 16; i++) {
        int id = 100001 + i;
        String service = i % 2 == 0 ? "Payment" : "Inventory";
        tasks.add(
            () -> {
              try (var client = session()) {
                for (int round = 0; round < 3; round++) {
                  ask(client, "Why did " + service + " fail?", 200);
                  var answer = ask(client, "What is the fix?", 200).path("answer").asText();
                  assertTrue(answer.contains(service));
                  assertFalse(answer.contains(service.equals("Payment") ? "Inventory" : "Payment"));
                  var result = ask(client, "Show asset " + id, 200);
                  assertEquals(id, result.at("/data/rows/0/asset_id").asInt());
                  assertEquals(1, result.at("/data/count").asInt());
                }
              }
              return null;
            });
      }
      for (var task : pool.invokeAll(tasks)) task.get();
    }
  }

  @Test
  void httpClientErrorsKeepTheirStatus() throws Exception {
    try (var client = session()) {
      var missing = HttpRequest.newBuilder(endpoint.resolve("/unmapped-resource")).GET().build();
      var wrongMethod =
          HttpRequest.newBuilder(endpoint).PUT(HttpRequest.BodyPublishers.noBody()).build();
      var wrongType =
          HttpRequest.newBuilder(endpoint)
              .header("Content-Type", "text/plain")
              .POST(HttpRequest.BodyPublishers.ofString("sensitive input"))
              .build();
      for (var check : Map.of(missing, 404, wrongMethod, 405, wrongType, 415).entrySet()) {
        var result = client.send(check.getKey(), HttpResponse.BodyHandlers.ofString());
        assertEquals(check.getValue(), result.statusCode());
        assertFalse(result.body().contains("sensitive input"));
        assertFalse(result.body().contains("java.lang"));
      }
    }
  }
}
