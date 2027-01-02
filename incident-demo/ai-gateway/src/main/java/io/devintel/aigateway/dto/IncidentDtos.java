package io.devintel.aigateway.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

/** Raw observations, normalized evidence and investigation results. */
public final class IncidentDtos {
    private IncidentDtos() {}

    public enum Kind { LOG, METRIC, DEPLOYMENT, TRACE }

    public record Event(
        @NotNull Instant time,
        @NotNull Kind kind,
        @NotBlank @Size(max = 100) String service,
        @NotBlank @Size(max = 2000) String message
    ) {}

    public record Evidence(int id, Instant time, Kind kind, String service, String message) {}
    public record Hypothesis(String cause, int signalTypes, List<Integer> evidenceIds, String nextCheck) {}
    public record Investigation(List<Evidence> timeline, List<Hypothesis> hypotheses,
                                List<String> observedServices, List<Integer> deploymentIds,
                                String assessment) {}
}
