package devintel;

import static org.junit.jupiter.api.Assertions.*;

import devintel.service.*;
import java.nio.file.*;
import org.junit.jupiter.api.Test;

class IncidentLogTest {
  private void checkLine(FailureSite site, String fragment) throws Exception {
    assertNotNull(site);
    assertTrue(site.line() > 0);
    assertTrue(site.code().contains(fragment), site.code());
    var lines = Files.readAllLines(Path.of("src/main/java/devintel/service", site.file()));
    assertEquals(lines.get(site.line() - 1).strip(), site.code());
  }

  @Test
  void failureEvidenceSurvivesRecoveryAndMatchesThisBuild() throws Exception {
    var monitor = new IncidentMonitor(new HealthEndpoints(""));
    assertEquals(3, monitor.snapshot().history().size());
    var history = monitor.run(false).history();
    assertEquals(5, history.size());
    for (var event : history) {
      if (event.level().equals("ERROR")) {
        checkLine(
            event.source(),
            event.service().equals("Payment")
                ? "Currency.getInstance(currency)"
                : "requested > available");
        assertFalse(event.cause().isBlank());
        assertFalse(event.fix().isBlank());
      } else assertNull(event.source());
    }
    var text = monitor.report("Show Payment failure logs");
    assertTrue(text.contains("IncidentMonitor.java:"));
    assertTrue(text.contains("payment()"));
    assertFalse(text.contains("Recovered"));
    assertFalse(text.contains("Inventory"));
    assertEquals(5, monitor.run(false).history().size());
    assertEquals(7, monitor.run(true).history().size());
  }

  @Test
  void unreachableEndpointOnlyIdentifiesLocalProbe() throws Exception {
    var monitor =
        new IncidentMonitor(
            new HealthEndpoints(
                "One=http://127.0.0.1:1/a,Two=http://127.0.0.1:1/b,Three=http://127.0.0.1:1/c"));
    for (var check : monitor.snapshot().checks()) {
      assertFalse(check.up());
      checkLine(check.source(), "client.send(");
    }
    var report = monitor.report("Show failure logs");
    assertTrue(report.contains("Local probe"));
    assertFalse(report.contains("Root cause"));
  }
}
