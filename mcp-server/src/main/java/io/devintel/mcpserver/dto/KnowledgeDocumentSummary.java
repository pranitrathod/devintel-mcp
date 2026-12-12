package io.devintel.mcpserver.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.UUID;

public record KnowledgeDocumentSummary(UUID id, String title, String status,
                                       @JsonProperty("created_at") String createdAt) {}
