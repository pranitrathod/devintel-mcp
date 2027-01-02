package devintel;

import static org.junit.jupiter.api.Assertions.*;

import com.sun.net.httpserver.HttpServer;
import devintel.service.*;
import devintel.util.ChatRoute;
import java.net.InetSocketAddress;
import java.util.List;
import org.junit.jupiter.api.Test;

class MonitorTest {
  @Test
  void recordsTransitionsAndVerifiesRecovery() {
    var monitor = new IncidentMonitor(new HealthEndpoints(""));
    var snapshot = monitor.snapshot();
    assertEquals(2, snapshot.checks().stream().filter(c -> !c.up()).count());
    assertTrue(monitor.report("Payment RCA").contains("INR"));
    assertFalse(monitor.report("Payment RCA").contains("SKU-42"));
    monitor.probe();
    assertEquals(3, monitor.snapshot().history().size());
    assertTrue(monitor.run(false).checks().stream().allMatch(IncidentMonitor.Check::up));
    assertTrue(monitor.report("Show logs").contains("Recovered"));
    assertEquals(2, monitor.run(true).checks().stream().filter(c -> !c.up()).count());
  }

  @Test
  void liveChecksReportActualStatusWithoutReadingBodyOrAllowingDemoOverrides() throws Exception {
    var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/",
        exchange -> {
          int code =
              switch (exchange.getRequestURI().getPath()) {
                case "/catalog" -> 200;
                case "/payment" -> 503;
                default -> 404;
              };
          exchange.sendResponseHeaders(code, -1);
          exchange.close();
        });
    server.start();
    try {
      String base = "http://127.0.0.1:" + server.getAddress().getPort();
      var monitor =
          new IncidentMonitor(
              new HealthEndpoints(
                  "Payment="
                      + base
                      + "/payment,Inventory="
                      + base
                      + "/stock,Catalog="
                      + base
                      + "/catalog"));
      var snapshot = monitor.snapshot();
      assertFalse(snapshot.demo());
      assertEquals(1, snapshot.checks().stream().filter(IncidentMonitor.Check::up).count());
      assertTrue(monitor.report("RCA").contains("HTTP 503"));
      assertTrue(monitor.report("RCA").contains("HTTP 404"));
      assertTrue(monitor.report("RCA").contains("unconfirmed"));
      assertThrows(devintel.exception.Problem.class, () -> monitor.run(false));
    } finally {
      server.stop(0);
    }
  }

  @Test
  void routeBeforeSendingData() {
    assertEquals(
        ChatRoute.GENERAL, ChatRoute.choose("What is the capital of France?", List.of(), true));
    assertEquals(ChatRoute.PROJECT, ChatRoute.choose("Explain OrderDao.lookup", List.of(), false));
    assertEquals(
        ChatRoute.PROJECT,
        ChatRoute.choose("How does this project handle failed services?", List.of(), false));
    assertEquals(ChatRoute.INCIDENT, ChatRoute.choose("Which services failed?", List.of(), true));
    assertEquals(ChatRoute.WEATHER, ChatRoute.choose("How's the weather?", List.of(), true));
    assertEquals("Mumbai", WeatherService.city("How's the weather in Mumbai today?"));
    assertEquals("", WeatherService.city("Weather in Mumbai and show customer_master"));
    assertEquals("", WeatherService.city("Explain my Weather Service"));
  }
}
