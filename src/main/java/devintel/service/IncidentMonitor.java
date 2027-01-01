package devintel.service;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/** Shared operator-configured checks or controlled examples, independent of imported code. */
@Service
public class IncidentMonitor {
  private static final Logger log = LoggerFactory.getLogger(IncidentMonitor.class);
  private static final Map<String, Integer> STOCK = Map.of("SKU-42", 3);
  private final Deque<Event> history = new ArrayDeque<>();
  private List<Check> checks = List.of();
  private final HealthEndpoints endpoints;
  private boolean faults;

  public IncidentMonitor(HealthEndpoints endpoints) {
    this.endpoints = endpoints;
    this.faults = !endpoints.configured();
  }

  private Instant checkedAt;

  public record Check(
      String service,
      boolean up,
      String observation,
      String cause,
      String fix,
      FailureSite source) {
    public Check(String service, boolean up, String observation, String cause, String fix) {
      this(service, up, observation, cause, fix, null);
    }
  }

  public record Event(
      Instant time,
      String service,
      String level,
      String message,
      String cause,
      String fix,
      FailureSite source) {
    String summary() {
      return time
          + " "
          + level
          + " "
          + service
          + " "
          + message
          + (source == null ? "" : " · " + source.location());
    }
  }

  public record Snapshot(
      Instant checkedAt, boolean demo, boolean faults, List<Check> checks, List<Event> history) {}

  private Check payment() {
    String currency = faults ? "IN" : "INR";
    try {
      var code = Currency.getInstance(currency);
      return new Check("Payment", true, "Validated currency " + code, "", "");
    } catch (IllegalArgumentException e) {
      return new Check(
          "Payment",
          false,
          "IllegalArgumentException at Currency.getInstance(" + currency + ")",
          "Checkout supplied a two-letter country code to the ISO 4217 currency validator.",
          "Map India to INR at checkout and validate the currency before submitting payment. Retry"
              + " the validation.",
          FailureSite.fromException(e));
    }
  }

  private Check inventory() {
    int requested = faults ? 5 : 2;
    int available = STOCK.get("SKU-42");
    if (requested > available) {
      return new Check(
          "Inventory",
          false,
          "RESERVATION_REJECTED SKU-42 requested=" + requested + " available=" + available,
          "The reservation exceeds available stock by "
              + (requested - available)
              + " units. The stock check correctly rejected it.",
          "Refresh availability and reduce the requested quantity or replenish stock before"
              + " retrying.",
          FailureSite.rule("inventory", "if (requested > available)"));
    }
    return new Check(
        "Inventory", true, "Stock check passed for " + requested + " units of SKU-42", "", "");
  }

  private Check catalog() {
    boolean present = STOCK.containsKey("SKU-42");
    return present
        ? new Check("Catalog", true, "SKU-42 found in the catalog", "", "")
        : new Check(
            "Catalog",
            false,
            "SKU_NOT_FOUND",
            "SKU-42 is missing from the catalog.",
            "Restore the catalog entry.",
            FailureSite.rule("catalog", "boolean present = STOCK.containsKey("));
  }

  @Scheduled(fixedDelay = 15000)
  public synchronized void probe() {
    var current =
        endpoints.configured() ? endpoints.poll() : List.of(payment(), inventory(), catalog());
    checkedAt = Instant.now();
    for (var check : current) {
      var previous = checks.stream().filter(c -> c.service().equals(check.service())).findFirst();
      if (previous.filter(check::equals).isPresent()) continue;
      String level = check.up() ? "INFO" : "ERROR";
      String message =
          (check.up() && previous.isPresent() && !previous.get().up() ? "Recovered • " : "")
              + check.observation();
      history.addFirst(
          new Event(
              checkedAt,
              check.service(),
              level,
              message,
              check.cause(),
              check.fix(),
              check.source()));
      if (history.size() > 60) history.removeLast();
      var entry = endpoints.configured() && !check.up() ? log.atError() : log.atInfo();
      entry.log(
          "monitor={} service={} result={} source={}",
          endpoints.configured() ? "http" : "synthetic",
          check.service(),
          message,
          check.source() == null ? "-" : check.source().location());
    }
    checks = current;
  }

  public synchronized Snapshot snapshot() {
    if (checks.isEmpty()) probe();
    return new Snapshot(checkedAt, !endpoints.configured(), faults, checks, List.copyOf(history));
  }

  public synchronized Snapshot run(boolean injectFaults) {
    if (endpoints.configured())
      throw new devintel.exception.Problem(
          "Scenario controls are unavailable for HTTP health checks.");
    faults = injectFaults;
    probe();
    return snapshot();
  }

  private static boolean mentions(String question, String service) {
    String name = java.util.regex.Pattern.quote(service);
    return question.matches("(?is).*(?<![a-z0-9_-])" + name + "(?![a-z0-9_-]).*");
  }

  public String subject(String question) {
    return snapshot().checks().stream()
        .map(Check::service)
        .filter(name -> mentions(question, name))
        .collect(Collectors.joining(" "));
  }

  public String report(String question) {
    var snapshot = snapshot();
    var names =
        snapshot.checks().stream()
            .map(Check::service)
            .filter(name -> mentions(question, name))
            .toList();
    boolean healthyOnly =
        names.isEmpty()
            && question.matches("(?is).*\\b(healthy|up|running|passed)\\b.*")
            && !question.matches("(?is).*\\b(down|failed|failing)\\b.*");
    boolean failedOnly =
        names.isEmpty()
            && question.matches("(?is).*\\b(failed|down|failing)\\b.*")
            && !question.matches("(?is).*\\b(healthy|up|running|passed)\\b.*");
    String details =
        snapshot.checks().stream()
            .filter(c -> (!healthyOnly || c.up()) && (!failedOnly || !c.up()))
            .filter(c -> names.isEmpty() || names.contains(c.service()))
            .map(
                c ->
                    c.service()
                        + (c.up() ? " • Passed — " : " • Failed — ")
                        + c.observation()
                        + (c.source() == null
                            ? ""
                            : (snapshot.demo() ? "\nSource · " : "\nLocal probe · ")
                                + c.source().location()
                                + "\n"
                                + c.source().code())
                        + (c.up()
                            ? ""
                            : (snapshot.demo() ? "\nRoot cause — " : "\nObservation — ")
                                + c.cause()
                                + (snapshot.demo() ? "\nFix — " : "\nNext step — ")
                                + c.fix()))
            .collect(Collectors.joining("\n\n"));
    if (details.isEmpty()) details = healthyOnly ? "No checks passed." : "All checks passed.";
    if (question.matches("(?is).*\\blogs?\\b.*")) {
      boolean errorsOnly = question.matches("(?is).*\\b(errors?|failures?|failed)\\b.*");
      String recent =
          snapshot.history().stream()
              .filter(e -> !errorsOnly || e.level().equals("ERROR"))
              .filter(e -> names.isEmpty() || names.contains(e.service()))
              .limit(10)
              .map(Event::summary)
              .collect(Collectors.joining("\n"));
      details +=
          "\n\nRecent events\n" + (recent.isBlank() ? "No matching events retained." : recent);
    }
    return (snapshot.demo() ? "Synthetic checks at " : "HTTP checks at ")
        + snapshot.checkedAt()
        + "\n"
        + details;
  }
}
