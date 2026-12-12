package io.devintel.aigateway.analysis;

import io.devintel.aigateway.service.IncidentService;
import static io.devintel.aigateway.dto.IncidentDtos.*;
import static io.devintel.aigateway.dto.CaseDtos.*;
import java.time.Duration;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

@Service
public class Correlation {
    private static final Pattern LATENCY = Pattern.compile("p95_ms=(\\d{1,7}(?:\\.\\d{1,3})?)");
    private static final double ALERT_LATENCY_MS = 1000;
    private static final int SIGNAL_WINDOW_SECONDS = 300;
    private static final int MAX_WINDOW_MINUTES = 30;

    private final IncidentService incidentService;

    public Correlation(IncidentService incidentService) {
        this.incidentService = incidentService;
    }

    public Case evaluate(String key, Batch batch, boolean synthetic) {
        if (batch == null) {
            throw new IllegalArgumentException("Incident batch required");
        }
        Investigation investigation = incidentService.investigate(batch.events());
        List<Link> links = validateLinks(batch.links());
        List<Evidence> events = investigation.timeline();
        validateWindow(events);

        Set<Integer> triggers = new LinkedHashSet<>();
        List<Sample> latency = new ArrayList<>();
        Map<String, Deque<Evidence>> recentSignals = new HashMap<>();

        for (Evidence event : events) {
            recordLatency(event, latency, triggers);
            correlateSignals(event, investigation, recentSignals, triggers);
        }

        Set<String> exposed = findExposedServices(events, triggers, links);
        String severity = triggers.isEmpty() ? "NORMAL" : exposed.size() >= 3 ? "SEV 1" : "SEV 2";
        return new Case(key, synthetic, investigation, links, latency, exposed,
            List.copyOf(triggers), severity);
    }

    private List<Link> validateLinks(List<Link> links) {
        if (links == null) {
            return List.of();
        }
        if (links.size() > 30 || links.stream().anyMatch(link ->
                link == null || invalidService(link.caller()) || invalidService(link.target()))) {
            throw new IllegalArgumentException("Invalid service graph");
        }
        return links;
    }

    private boolean invalidService(String service) {
        return service == null || !service.matches("[a-zA-Z0-9_.-]{1,64}");
    }

    private void validateWindow(List<Evidence> events) {
        Duration duration = Duration.between(events.getFirst().time(), events.getLast().time());
        if (duration.compareTo(Duration.ofMinutes(MAX_WINDOW_MINUTES)) > 0) {
            throw new IllegalArgumentException("Limit each correlation window to 30 minutes");
        }
    }

    private void recordLatency(Evidence event, List<Sample> latency, Set<Integer> triggers) {
        if (event.kind() != Kind.METRIC) {
            return;
        }
        var match = LATENCY.matcher(event.message());
        if (match.matches()) {
            double millis = Double.parseDouble(match.group(1));
            latency.add(new Sample(event.time(), millis));
            if (millis >= ALERT_LATENCY_MS) {
                triggers.add(event.id());
            }
        }
    }

    // Two distinct matching signal types within five minutes on the same service.
    private void correlateSignals(Evidence event, Investigation investigation,
                                  Map<String, Deque<Evidence>> recentSignals, Set<Integer> triggers) {
        if (event.kind() == Kind.DEPLOYMENT || investigation.hypotheses().stream()
                .noneMatch(hypothesis -> hypothesis.evidenceIds().contains(event.id()))) {
            return;
        }
        Deque<Evidence> window = recentSignals.computeIfAbsent(event.service(), key -> new ArrayDeque<>());
        while (!window.isEmpty() && window.peek().time().isBefore(event.time().minusSeconds(SIGNAL_WINDOW_SECONDS))) {
            window.remove();
        }
        window.add(event);
        if (window.stream().map(Evidence::kind).distinct().count() >= 2) {
            window.forEach(signal -> triggers.add(signal.id()));
        }
    }

    // Walk reverse caller edges until no additional services are exposed.
    private Set<String> findExposedServices(List<Evidence> events, Set<Integer> triggers,
                                            List<Link> links) {
        Set<String> exposed = new TreeSet<>();
        events.stream().filter(event -> triggers.contains(event.id()))
            .map(Evidence::service).forEach(exposed::add);
        int previousSize;
        do {
            previousSize = exposed.size();
            for (Link link : links) {
                if (exposed.contains(link.target())) {
                    exposed.add(link.caller());
                }
            }
        } while (exposed.size() > previousSize);
        return exposed;
    }

    public List<String> related(Case current, List<Case> history) {
        List<String> causes = current.investigation().hypotheses().stream().map(Hypothesis::cause).toList();
        return history.stream()
            .filter(candidate -> candidate.synthetic() == current.synthetic()
                && !candidate.id().equals(current.id()))
            .filter(candidate -> candidate.investigation().timeline().getLast().time()
                .isBefore(current.investigation().timeline().getFirst().time()))
            .filter(candidate -> sharedCauses(candidate, causes) > 0)
            .sorted(Comparator.comparingLong((Case candidate) -> sharedCauses(candidate, causes)).reversed())
            .limit(3)
            .map(Case::id)
            .toList();
    }

    private long sharedCauses(Case candidate, List<String> causes) {
        return candidate.investigation().hypotheses().stream()
            .filter(hypothesis -> causes.contains(hypothesis.cause()))
            .count();
    }
}
