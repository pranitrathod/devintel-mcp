package io.devintel.aigateway;

import io.devintel.aigateway.analysis.IncidentAnalyzer;
import io.devintel.aigateway.dto.IncidentDtos;


import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static io.devintel.aigateway.dto.IncidentDtos.Kind.*;

class IncidentAnalyzerTest {
    private final IncidentAnalyzer analyzer = new IncidentAnalyzer();
    private IncidentDtos.Event event(int minute, IncidentDtos.Kind kind, String message) {
        return new IncidentDtos.Event(Instant.parse("2026-12-12T09:0"+minute+":00Z"), kind, "orders", message);
    }
    @Test void ranksIndependentSignalTypesAndRetainsEvidenceIds() {
        var result = analyzer.investigate(List.of(
            event(3, LOG, "HikariPool connection is not available"),
            event(1, DEPLOYMENT, "release 42"),
            event(2, METRIC, "pool utilization high"),
            event(4, LOG, "read timed out")));
        assertEquals(List.of(2,3,1,4), result.timeline().stream().map(IncidentDtos.Evidence::id).toList());
        assertEquals("Database connection pool pressure", result.hypotheses().getFirst().cause());
        assertEquals(2, result.hypotheses().getFirst().signalTypes());
        assertEquals(List.of(3,1), result.hypotheses().getFirst().evidenceIds());
        assertEquals(List.of(2), result.deploymentIds());
    }
    @Test void deploymentAloneIsNotRootCause() {
        var result = analyzer.investigate(List.of(event(1, DEPLOYMENT, "HikariPool change")));
        assertTrue(result.hypotheses().isEmpty());
    }
    @Test void validatesInput() {
        assertThrows(IllegalArgumentException.class, () -> analyzer.investigate(List.of()));
        assertThrows(IllegalArgumentException.class, () -> analyzer.investigate(List.of(event(1, LOG, " "))));
    }
}
