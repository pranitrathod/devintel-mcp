package io.devintel.aigateway.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import io.devintel.aigateway.dto.IncidentDtos.Event;

public record IncidentInvestigationRequest(
    @NotEmpty(message = "At least one event is required")
    @Size(max = 100, message = "At most 100 events are allowed")
    List<@NotNull @Valid Event> events
) {}
