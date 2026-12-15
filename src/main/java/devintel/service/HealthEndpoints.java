package devintel.service;

import devintel.service.IncidentMonitor.Check;
import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Only the operator can configure probes. No redirects, response payloads or credentials. */
@Component
public class HealthEndpoints {
  private final HttpClient client =
      HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
  private final Map<String, URI> targets = new LinkedHashMap<>();

  public HealthEndpoints(@Value("${MONITOR_ENDPOINTS:}") String config) {
    if (config.isBlank()) return;
    for (String entry : config.split(",", -1)) {
      String[] pair = entry.strip().split("=", 2);
      if (pair.length != 2
          || !pair[0].matches("[A-Za-z][A-Za-z0-9-]{1,29}")
          || !pair[1].matches("https?://(127[.]0[.]0[.]1|localhost):[0-9]{1,5}/[a-zA-Z0-9/_-]*"))
        throw new IllegalArgumentException("Expected Name=http://localhost:port/health");
      URI uri = URI.create(pair[1]);
      if (uri.getPort() < 1 || uri.getPort() > 65535)
        throw new IllegalArgumentException("Invalid health port");
      if (targets.keySet().stream().anyMatch(pair[0]::equalsIgnoreCase)
          || targets.containsValue(uri))
        throw new IllegalArgumentException("Use a unique service name and URL for each check");
      targets.put(pair[0], uri);
    }
    if (targets.size() != 3)
      throw new IllegalArgumentException("Configure exactly three named services");
  }

  public boolean configured() {
    return !targets.isEmpty();
  }

  public List<Check> poll() {
    return targets.entrySet().stream().map(e -> probe(e.getKey(), e.getValue())).toList();
  }

  private Check probe(String name, URI url) {
    var request = HttpRequest.newBuilder(url).timeout(Duration.ofSeconds(3)).GET().build();
    try {
      int status = client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
      if (status >= 200 && status < 300) return new Check(name, true, "HTTP " + status, "", "");
      return new Check(
          name,
          false,
          "HTTP " + status,
          "Health endpoint returned a non-success status. Internal cause unconfirmed.",
          status < 500
              ? "Verify the configured health path and access policy."
              : "Inspect service logs at the check time and test downstream dependencies.",
          FailureSite.probe());
    } catch (HttpTimeoutException e) {
      return new Check(
          name,
          false,
          "HTTP timeout",
          "The endpoint missed the probe deadline. Internal cause unconfirmed.",
          "Check response latency and blocked request threads.",
          FailureSite.probe());
    } catch (IOException e) {
      return new Check(
          name,
          false,
          e instanceof java.net.ConnectException ? "Connection failed" : "Health request failed",
          "Unable to reach the health endpoint. Process state unknown.",
          "Check the listening port, service process and TLS configuration.",
          FailureSite.probe());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return new Check(
          name,
          false,
          "Check interrupted",
          "Service state unknown.",
          "Retry the probe.",
          FailureSite.probe());
    }
  }
}
