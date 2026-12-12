package io.devintel.aigateway;

import java.time.Instant;
import java.util.*;
import org.springframework.stereotype.Service;

@Service
class IncidentAnalyzer {
    enum Kind { LOG, METRIC, DEPLOYMENT, TRACE }
    record Event(@jakarta.validation.constraints.NotNull Instant time,
                 @jakarta.validation.constraints.NotNull Kind kind,
                 @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max=100) String service,
                 @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max=2000) String message) {}
    record Evidence(int id, Instant time, Kind kind, String service, String message) {}
    record Hypothesis(String cause, int signalTypes, List<Integer> evidenceIds, String nextCheck) {}
    record Investigation(List<Evidence> timeline, List<Hypothesis> hypotheses, List<String> observedServices,
                         List<Integer> deploymentIds, String assessment) {}
    private record Rule(String cause, List<String> signatures, String nextCheck) {}
    private static final List<Rule> RULES = List.of(
        new Rule("Database connection pool pressure", List.of("connection is not available", "connection pool exhausted", "hikaripool", "pool utilization", "pending connections"), "Check active versus maximum connections, slow queries, and connection leaks."),
        new Rule("Downstream dependency timeout", List.of("read timed out", "upstream timeout", "gateway timeout", "deadline exceeded", "sockettimeoutexception"), "Inspect downstream traces, latency, retry volume and timeout budgets."),
        new Rule("Memory pressure", List.of("outofmemoryerror", "oomkilled", "heap utilization", "gc overhead limit"), "Inspect heap usage, GC pauses, allocation rates and container memory limits."),
        new Rule("Kafka consumer backlog", List.of("consumer lag", "rebalance in progress", "max.poll.interval", "offset commit failed"), "Check partition lag, consumer throughput, rebalance frequency and processing time."),
        new Rule("Database lock contention", List.of("deadlock detected", "lock wait timeout", "ora-00060", "blocked transaction"), "Inspect blocking transactions, lock order and transaction duration.")
    );

    Investigation investigate(List<Event> events) {
        if (events == null || events.isEmpty() || events.size() > 100)
            throw new IllegalArgumentException("Provide 1 to 100 events.");
        var timeline = new ArrayList<Evidence>();
        for (int i = 0; i < events.size(); i++) {
            Event e = events.get(i);
            if (e == null || e.time() == null || e.kind() == null || e.service() == null ||
                e.service().isBlank() || e.service().length() > 100 || e.message() == null ||
                e.message().isBlank() || e.message().length() > 2000)
                throw new IllegalArgumentException("Each event needs time, kind, service (max 100) and message (max 2000).");
            timeline.add(new Evidence(i+1, e.time(), e.kind(), e.service().strip(), e.message()));
        }
        timeline.sort(Comparator.comparing(Evidence::time).thenComparingInt(Evidence::id));
        var hypotheses = new ArrayList<Hypothesis>();
        for (Rule rule : RULES) {
            var hits = timeline.stream().filter(e -> e.kind() != Kind.DEPLOYMENT)
                .filter(e -> rule.signatures().stream().anyMatch(s -> e.message().toLowerCase(Locale.ROOT).contains(s))).toList();
            if (!hits.isEmpty()) {
                int types = (int) hits.stream().map(Evidence::kind).distinct().count();
                hypotheses.add(new Hypothesis(rule.cause(), types, hits.stream().map(Evidence::id).toList(), rule.nextCheck()));
            }
        }
        hypotheses.sort(Comparator.comparingInt(Hypothesis::signalTypes).reversed()
            .thenComparing(Comparator.comparingInt((Hypothesis h) -> h.evidenceIds().size()).reversed())
            .thenComparing(h -> timeline.stream().filter(e -> h.evidenceIds().contains(e.id())).findFirst().orElseThrow().time())
            .thenComparing(Hypothesis::cause));
        return new Investigation(List.copyOf(timeline), List.copyOf(hypotheses),
            timeline.stream().map(Evidence::service).distinct().sorted().toList(),
            timeline.stream().filter(e -> e.kind() == Kind.DEPLOYMENT).map(Evidence::id).toList(),
            hypotheses.isEmpty() ? "Insufficient matching evidence. Collect additional logs, metrics and traces."
                : "Ranked signature matches are hypotheses, not confirmed causes. Validate with independent telemetry. Deployment proximity alone does not establish causality.");
    }
}
