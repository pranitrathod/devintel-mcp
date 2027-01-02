package io.devintel.aigateway.lab;

import io.devintel.aigateway.dto.CaseDtos.Case;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record LabRun(UUID id, int burst, List<Measurement> measurements, Case incident) {
    public enum Phase { BASELINE, BURST, RECOVERY }
    public record Hop(String service, String traceId, String spanId, Instant observedAt,
                      int statusCode, long elapsedUs, String signal) {}
    public record Measurement(Phase phase, Hop hop) {}
}
