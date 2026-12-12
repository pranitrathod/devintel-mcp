package io.devintel.aigateway.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record CodeExplanationRequest(
    @NotBlank @Size(max = 500) String question,
    @NotEmpty @Size(max = 12)
    List<@NotNull @Size(max = 900) String> facts
) {}
