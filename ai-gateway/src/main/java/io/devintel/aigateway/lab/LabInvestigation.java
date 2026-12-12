package io.devintel.aigateway.lab;

import io.devintel.aigateway.analysis.Correlation;
import io.devintel.aigateway.dto.CaseDtos.*;
import io.devintel.aigateway.dto.IncidentDtos.*;
import io.devintel.aigateway.lab.LabRun.*;
import java.util.*;
import org.springframework.stereotype.Service;

@Service
public class LabInvestigation {
    private final Correlation correlation;

    public LabInvestigation(Correlation correlation) {
        this.correlation = correlation;
    }

    public Case evaluate(UUID id, List<Measurement> observations) {
        List<Event> events = new ArrayList<>();
        for (Phase phase : Phase.values()) {
            var hops = observations.stream().filter(m -> m.phase() == phase).map(Measurement::hop)
                .sorted(Comparator.comparing(Hop::observedAt)).toList();
            var entry = hops.stream().filter(h -> h.service().equals("checkout")).toList();
            long failures = entry.stream().filter(h -> h.statusCode() >= 500).count();
            events.add(new Event(entry.getLast().observedAt(), Kind.METRIC, "checkout",
                phase + " HTTP 5xx=" + failures + "/" + entry.size() + " synthetic load"));
            long unavailable = hops.stream().filter(h -> h.service().equals("inventory") && h.statusCode()==503).count();
            if (unavailable > 0) {
                events.add(new Event(hops.getLast().observedAt(), Kind.METRIC, "inventory",
                    phase + " inventory HTTP 503 count=" + unavailable));
            }
            // Keep one complete failing request per phase for RCA. The lab retains every span.
            hops.stream().filter(h -> h.statusCode() >= 500).findFirst().ifPresent(failed ->
                hops.stream().filter(h -> h.traceId().equals(failed.traceId())).forEach(h ->
                    events.add(new Event(h.observedAt(), Kind.TRACE, h.service(),
                        phase + " HTTP " + h.statusCode() + " " + h.signal() + " trace=" + h.traceId()))));
            var sorted = entry.stream().mapToLong(Hop::elapsedUs).sorted().toArray();
            long p95 = sorted[(int)Math.ceil(sorted.length * 0.95) - 1];
            events.add(new Event(entry.getLast().observedAt(), Kind.METRIC, "checkout",
                "p95_ms=" + Math.round(p95 / 1000.0)));
        }
        var links = List.of(new Link("checkout","orders"), new Link("orders","inventory"));
        return correlation.evaluate("LAB-" + id, new Batch(events, links), true);
    }
}
