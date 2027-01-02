package io.devintel.aigateway;

import io.devintel.aigateway.analysis.Correlation;
import io.devintel.aigateway.analysis.IncidentAnalyzer;
import io.devintel.aigateway.lab.LabInvestigation;
import io.devintel.aigateway.lab.LabRun.*;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LabInvestigationTest {
    private final LabInvestigation analyzer = new LabInvestigation(new Correlation(new IncidentAnalyzer()));

    private List<Measurement> measured(boolean rejected) {
        var samples = new ArrayList<Measurement>();
        for (Phase phase : Phase.values()) {
            boolean fail = phase == Phase.BURST && rejected;
            for (String service : List.of("inventory","orders","checkout")) {
                boolean inventory = service.equals("inventory");
                int status = fail ? (inventory ? 503 : 502) : 200;
                String signal = fail && inventory ? "capacity_rejected" : "response";
                samples.add(new Measurement(phase, new Hop(service, "trace-" + phase, service,
                    Instant.EPOCH.plusSeconds(phase.ordinal()), status, 200_000, signal)));
            }
        }
        return samples;
    }

    @Test void cleanRunDoesNotInventFailure() {
        var result = analyzer.evaluate(UUID.randomUUID(), measured(false));
        assertTrue(result.triggers().isEmpty());
        assertTrue(result.investigation().hypotheses().isEmpty());
        assertEquals("NORMAL", result.severity());
    }

    @Test void rejectedLookupCorrelatesWithErrorCountAndExposesCallers() {
        var result = analyzer.evaluate(UUID.randomUUID(), measured(true));
        assertTrue(result.synthetic());
        assertEquals(Set.of("checkout","orders","inventory"), result.exposed());
        assertEquals(2, result.investigation().hypotheses().getFirst().signalTypes());
        assertEquals(3, result.latency().size());
        assertTrue(result.investigation().timeline().stream()
            .anyMatch(event -> event.message().startsWith("RECOVERY HTTP 5xx=0/1")));
    }
}
