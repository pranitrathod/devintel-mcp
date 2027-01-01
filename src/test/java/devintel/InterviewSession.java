package devintel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;

/** One independent, authenticated browser for the opt-in HTTP tests. */
final class InterviewSession implements AutoCloseable {
  private final HttpClient http =
      HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
  private final URI server;
  private String token;

  InterviewSession(URI server) throws Exception {
    this.server = server;
    String body =
        "username="
            + credential("INTERVIEW_USERNAME")
            + "&password="
            + credential("INTERVIEW_PASSWORD");
    var login =
        HttpRequest.newBuilder(server.resolve("/auth/login"))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .header("X-CSRF-TOKEN", csrfToken())
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build();
    assertEquals(204, http.send(login, HttpResponse.BodyHandlers.discarding()).statusCode());
    token = csrfToken();
  }

  private String credential(String key) {
    String value = System.getenv(key);
    if (value == null)
      throw new IllegalStateException("Set " + key + " to run the interview tests.");
    return URLEncoder.encode(value, StandardCharsets.UTF_8);
  }

  private String csrfToken() throws Exception {
    var request = HttpRequest.newBuilder(server.resolve("/auth/csrf")).GET().build();
    String json = http.send(request, HttpResponse.BodyHandlers.ofString()).body();
    return new ObjectMapper().readTree(json).get("token").asText();
  }

  HttpResponse<String> send(HttpRequest request) throws Exception {
    var authenticated =
        HttpRequest.newBuilder(request, (key, value) -> true).header("X-CSRF-TOKEN", token).build();
    return http.send(authenticated, HttpResponse.BodyHandlers.ofString());
  }

  @Override
  public void close() {
    http.close();
  }
}
