package io.devintel.knowledgeservice.dto;

import java.time.Instant;
import java.util.UUID;
import com.fasterxml.jackson.annotation.JsonProperty;

public record DocumentResponse(UUID id, String title, String status,
                               @JsonProperty("created_at") Instant createdAt) {}
