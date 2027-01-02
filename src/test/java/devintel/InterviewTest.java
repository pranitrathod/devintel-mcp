package devintel;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.*;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * Run against an isolated, preloaded HelpDesk workspace with the demo incidents and asset schema.
 */
@EnabledIfSystemProperty(named = "interview", matches = "true")
class InterviewTest {
  private final ObjectMapper mapper = new ObjectMapper();
  private final URI chat =
      URI.create("http://127.0.0.1:" + Integer.getInteger("interviewPort", 8080) + "/api/chat");

  @Test
  void interview() throws Exception {
    List<String> failures = new ArrayList<>();
    int count = 0;
    try (var http = new InterviewSession(chat)) {
      for (String line : Files.readAllLines(Path.of("src/test/resources/interview.tsv"))) {
        if (line.isBlank()) {
          assertEquals(200, http.send(HttpRequest.newBuilder(chat).DELETE().build()).statusCode());
          continue;
        }
        var pair = line.split("\\t", 2);
        var request =
            HttpRequest.newBuilder(chat)
                .timeout(Duration.ofSeconds(195))
                .header("Content-Type", "application/json")
                .POST(
                    HttpRequest.BodyPublishers.ofString(
                        mapper.writeValueAsString(Map.of("question", pair[0]))))
                .build();
        var response = http.send(request);
        var body = mapper.readTree(response.body());
        count++;
        if (pair[0].equals("How are duplicate tickets prevented?")) {
          String flow = body.path("answer").asText();
          assertTrue(
              flow.contains("Return existing")
                  && flow.contains("HttpStatus.CONFLICT")
                  && flow.contains("getPriority()"),
              "Retry branch evidence missing");
        }
        if (pair[0].equals("Explain TicketServiceImpl.create")) {
          String detail = body.path("answer").asText();
          assertTrue(
              detail.contains("requester")
                  && detail.contains("tickets.save")
                  && !detail.toLowerCase(Locale.ROOT).contains("email"));
        }
        if (pair[0].equals("What is the fix?"))
          assertFalse(
              body.path("answer").asText().contains("Inventory"),
              "Payment follow-up lost its subject");
        if (pair[0].equals("Which tables are used?"))
          assertFalse(
              body.path("tables").toString().matches(".*\\\"(ticket_id|ticket|appuser)\\\".*"),
              "False table from JPQL or UPSERT");
        if (!matches(body, pair[1], response.statusCode()))
          failures.add(
              count + " " + pair[0] + " expected " + pair[1] + " HTTP " + response.statusCode());
      }
    }
    assertEquals(59, count);
    assertTrue(failures.isEmpty(), String.join("\n", failures));
  }

  private boolean matches(JsonNode body, String expected, int status) {
    var evidence = body.path("evidence");
    var message = body.path("answer").asText(body.path("detail").asText()).toLowerCase(Locale.ROOT);
    if (status >= 500) return false;
    if (expected.equals("!"))
      return status == 422 && evidence.isEmpty() && message.contains("match");
    if (expected.startsWith("@"))
      return StreamSupport.stream(evidence.spliterator(), false)
          .anyMatch(
              ref ->
                  ref.path("symbol").asText().equals(expected.substring(1))
                      && ref.path("firstLine").asInt() > 0);
    if (expected.startsWith("#")) {
      var rows = body.path("data").path("rows");
      if (expected.equals("#node-245")
          && (rows.size() != 1
              || rows.path(0).path("asset_id").asLong() != 100245
              || body.path("data").path("parameters").path("p0").asLong() != 100245)) return false;
      for (var row : rows)
        for (var value : row) if (value.asText().equals(expected.substring(1))) return true;
      return false;
    }
    return message.contains(expected.toLowerCase(Locale.ROOT));
  }
}
