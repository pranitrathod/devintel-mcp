package devintel;

import static org.junit.jupiter.api.Assertions.*;

import com.sun.net.httpserver.HttpServer;
import devintel.service.HealthEndpoints;
import devintel.service.IncidentMonitor;
import java.net.InetSocketAddress;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class MonitorBoundaryTest {
  @ParameterizedTest
  @ValueSource(
      strings = {
        "Api=http://localhost:1/a,api=http://localhost:2/b,Worker=http://localhost:3/c",
        "Api=http://localhost:1/a,Jobs=http://localhost:1/a,Worker=http://localhost:3/c",
        "Api=http://localhost:1/a,Jobs=http://localhost:2/b,Worker=http://localhost:3/c,",
        "Api=http://localhost:0/a,Jobs=http://localhost:2/b,Worker=http://localhost:3/c",
        "Api=http://localhost:65536/a,Jobs=http://localhost:2/b,Worker=http://localhost:3/c",
        "Api=http://example.com:1/a,Jobs=http://localhost:2/b,Worker=http://localhost:3/c",
        "Api=http://localhost:1/a?key=x,Jobs=http://localhost:2/b,Worker=http://localhost:3/c",
        "Api=http://localhost:1/a,Jobs=http://localhost:2/b,Third=http://localhost:3/c,Fourth=http://localhost:4/d"
      })
  void invalidConfigurationFailsClosed(String config) {
    assertThrows(IllegalArgumentException.class, () -> new HealthEndpoints(config));
  }

  @Test
  void singleEndpointReceivesOneGetPerRoundRegardlessOfDashboardReads() throws Exception {
    var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    var reads = new AtomicInteger();
    server.createContext(
        "/health",
        exchange -> {
          if ("GET".equals(exchange.getRequestMethod())) reads.incrementAndGet();
          exchange.sendResponseHeaders(204, -1);
          exchange.close();
        });
    server.start();
    try {
      var endpoint = "Orders=http://127.0.0.1:" + server.getAddress().getPort() + "/health";
      var monitor = new IncidentMonitor(new HealthEndpoints(endpoint));
      monitor.probe();
      for (int i = 0; i < 20; i++) {
        var snapshot = monitor.snapshot();
        assertEquals(1, snapshot.checks().size());
        assertTrue(snapshot.checks().getFirst().up());
      }
      assertEquals(1, reads.get());
      monitor.probe();
      assertEquals(2, reads.get());
    } finally {
      server.stop(0);
    }
  }

  @Test
  void retainedHistoryHasBoundedSizeAndOldSnapshotsStayUnchanged() {
    var monitor = new IncidentMonitor(new HealthEndpoints(""));
    var initial = monitor.snapshot();
    for (int i = 0; i < 80; i++) monitor.run(i % 2 != 0);
    assertEquals(60, monitor.snapshot().history().size());
    assertEquals(3, initial.history().size());
    assertTrue(monitor.report("Which services failed?").startsWith("Synthetic checks"));
    assertEquals("Payment", monitor.subject("Payment status"));
    assertEquals("", monitor.subject("PaymentGateway status"));
  }

  @Test
  void noRedirectsAndNoInferredRootCause() throws Exception {
    var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    var hits = new AtomicInteger();
    server.createContext(
        "/",
        exchange -> {
          var path = exchange.getRequestURI().getPath();
          if (path.equals("/redirect")) exchange.getResponseHeaders().set("Location", "/target");
          if (path.equals("/target")) hits.incrementAndGet();
          exchange.sendResponseHeaders(
              path.equals("/redirect") ? 302 : path.equals("/denied") ? 403 : 204, -1);
          exchange.close();
        });
    server.start();
    try {
      String url = "http://127.0.0.1:" + server.getAddress().getPort();
      var monitor =
          new IncidentMonitor(
              new HealthEndpoints(
                  "Api=" + url + "/ok,Api-v2=" + url + "/redirect,Orders=" + url + "/denied"));
      assertEquals("Api-v2", monitor.subject("Is API-v2 up?"));
      assertEquals(0, hits.get());
      String answer = monitor.report("Api-v2 status");
      assertTrue(answer.contains("HTTP 302"));
      assertFalse(answer.contains("Root cause"));
      assertFalse(answer.contains("HTTP 204"));
      assertFalse(answer.contains("Synthetic"));
      assertTrue(monitor.report("Orders status").contains("HTTP 403"));
    } finally {
      server.stop(0);
    }
  }
}
