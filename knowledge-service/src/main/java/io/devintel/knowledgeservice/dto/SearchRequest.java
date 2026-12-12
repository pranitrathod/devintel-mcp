package io.devintel.knowledgeservice.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SearchRequest(
    @NotBlank(message = "Search query is required")
    @Size(max = 2000, message = "Search query must not exceed 2000 characters")
    String query,

    @Min(value = 1, message = "topK must be at least 1")
    @Max(value = 10, message = "topK must not exceed 10")
    Integer topK
) {}
