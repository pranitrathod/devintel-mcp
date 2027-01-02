package io.devintel.aigateway.analysis;

import io.devintel.aigateway.dto.IncidentDtos.Event;
import io.devintel.aigateway.dto.IncidentDtos.Evidence;
import io.devintel.aigateway.dto.IncidentDtos.Hypothesis;
import io.devintel.aigateway.dto.IncidentDtos.Investigation;
import io.devintel.aigateway.dto.IncidentDtos.Kind;
import io.devintel.aigateway.service.IncidentService;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;

/** Produces ranked, evidence-linked hypotheses from submitted observations. */
@Service
public class IncidentAnalyzer implements IncidentService {
    private static final int MAX_EVENTS = 100;
    private static final int MAX_SERVICE_LENGTH = 100;
    private static final int MAX_MESSAGE_LENGTH = 2000;

    private record Rule(String cause, List<String> signatures, String nextCheck) {}

    private static final List<Rule> RULES = List.of(
        new Rule("Inventory concurrency limit reached",
            List.of("capacity_rejected", "inventory http 503 count="),
            "Compare rejected spans with concurrent stock lookups. Reduce concurrency and verify recovery."),
        new Rule("Database connection pool pressure",
            List.of("connection is not available", "connection pool exhausted", "hikaripool",
                "pool utilization", "pending connections"),
            "Check active versus maximum connections, slow queries, and connection leaks."),
        new Rule("Downstream dependency timeout",
            List.of("read timed out", "upstream timeout", "gateway timeout",
                "deadline exceeded", "sockettimeoutexception"),
            "Inspect downstream traces, latency, retry volume and timeout budgets."),
        new Rule("Memory pressure",
            List.of("outofmemoryerror", "oomkilled", "heap utilization", "gc overhead limit"),
            "Inspect heap usage, GC pauses, allocation rates and container memory limits."),
        new Rule("Kafka consumer backlog",
            List.of("consumer lag", "rebalance in progress", "max.poll.interval", "offset commit failed"),
            "Check partition lag, consumer throughput, rebalance frequency and processing time."),
        new Rule("Database lock contention",
            List.of("deadlock detected", "lock wait timeout", "ora-00060", "blocked transaction"),
            "Inspect blocking transactions, lock order and transaction duration.")
    );

    @Override
    public Investigation investigate(List<Event> events) {
        List<Evidence> timeline = buildTimeline(events);
        List<Hypothesis> hypotheses = rankHypotheses(timeline);

        List<String> observedServices = timeline.stream()
            .map(Evidence::service).distinct().sorted().toList();
        List<Integer> deploymentIds = timeline.stream()
            .filter(event -> event.kind() == Kind.DEPLOYMENT)
            .map(Evidence::id).toList();

        String assessment = hypotheses.isEmpty()
            ? "Insufficient matching evidence. Collect additional logs, metrics and traces."
            : "Ranked signature matches are hypotheses, not confirmed causes. Validate with independent telemetry. "
                + "Deployment proximity alone does not establish causality.";

        return new Investigation(timeline, hypotheses, observedServices, deploymentIds, assessment);
    }

    private List<Evidence> buildTimeline(List<Event> events) {
        if (events == null || events.isEmpty() || events.size() > MAX_EVENTS) {
            throw new IllegalArgumentException("Provide 1 to 100 events.");
        }

        List<Evidence> timeline = new ArrayList<>();
        for (int index = 0; index < events.size(); index++) {
            Event event = events.get(index);
            validateEvent(event);
            // Keep stable evidence IDs from submission order, then sort chronologically.
            timeline.add(new Evidence(index + 1, event.time(), event.kind(),
                event.service().strip(), event.message()));
        }
        timeline.sort(Comparator.comparing(Evidence::time).thenComparingInt(Evidence::id));
        return List.copyOf(timeline);
    }

    private void validateEvent(Event event) {
        if (event == null || event.time() == null || event.kind() == null
                || event.service() == null || event.service().isBlank()
                || event.service().length() > MAX_SERVICE_LENGTH
                || event.message() == null || event.message().isBlank()
                || event.message().length() > MAX_MESSAGE_LENGTH) {
            throw new IllegalArgumentException(
                "Each event needs time, kind, service (max 100) and message (max 2000).");
        }
    }

    private List<Hypothesis> rankHypotheses(List<Evidence> timeline) {
        List<Hypothesis> hypotheses = new ArrayList<>();
        for (Rule rule : RULES) {
            List<Evidence> matches = timeline.stream()
                .filter(event -> matchesRule(event, rule)).toList();
            if (matches.isEmpty()) {
                continue;
            }

            int signalTypes = (int) matches.stream().map(Evidence::kind).distinct().count();
            List<Integer> evidenceIds = matches.stream().map(Evidence::id).toList();
            hypotheses.add(new Hypothesis(rule.cause(), signalTypes, evidenceIds, rule.nextCheck()));
        }

        // Prefer diverse signal types, then more supporting observations, then earlier onset.
        hypotheses.sort(Comparator.comparingInt(Hypothesis::signalTypes).reversed()
            .thenComparing(Comparator.comparingInt((Hypothesis h) -> h.evidenceIds().size()).reversed())
            .thenComparing(hypothesis -> firstObservation(hypothesis, timeline))
            .thenComparing(Hypothesis::cause));
        return List.copyOf(hypotheses);
    }

    private boolean matchesRule(Evidence event, Rule rule) {
        if (event.kind() == Kind.DEPLOYMENT) {
            return false; // A deployment alone is not evidence of causation.
        }
        String message = event.message().toLowerCase(Locale.ROOT);
        return rule.signatures().stream().anyMatch(message::contains);
    }

    private Instant firstObservation(Hypothesis hypothesis, List<Evidence> timeline) {
        return timeline.stream()
            .filter(event -> hypothesis.evidenceIds().contains(event.id()))
            .findFirst().orElseThrow().time();
    }
}
