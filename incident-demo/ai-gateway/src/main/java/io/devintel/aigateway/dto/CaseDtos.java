package io.devintel.aigateway.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import io.devintel.aigateway.dto.IncidentDtos.Event;
import io.devintel.aigateway.dto.IncidentDtos.Investigation;

/** Models shared by incident correlation and Redis storage. */
public final class CaseDtos {
    private CaseDtos() {}

    public record Link(
        @NotBlank @Pattern(regexp = "[a-zA-Z0-9_.-]{1,64}") String caller,
        @NotBlank @Pattern(regexp = "[a-zA-Z0-9_.-]{1,64}") String target
    ) {}

    public record Sample(Instant time, double millis) {}

    public record Batch(
        @NotEmpty @Size(max = 100) List<@NotNull @Valid Event> events,
        @Size(max = 30) List<@NotNull @Valid Link> links
    ) {}

    public record Case(String id, boolean synthetic, Investigation investigation,
                       List<Link> links, List<Sample> latency, Set<String> exposed,
                       List<Integer> triggers, String severity) {
        // Redis compares serialized evidence on replay. Keep set ordering stable across JSON round trips.
        public Case {
            exposed = java.util.Collections.unmodifiableSortedSet(new java.util.TreeSet<>(exposed));
        }
    }
}
