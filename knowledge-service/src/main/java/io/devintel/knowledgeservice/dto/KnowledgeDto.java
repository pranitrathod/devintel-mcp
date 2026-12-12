package io.devintel.knowledgeservice.dto;

import java.time.Instant;
import java.util.UUID;
import com.fasterxml.jackson.annotation.JsonProperty;

public final class KnowledgeDto {
    private KnowledgeDto() {}

    public record Upload(String title, String text) {}
    public record Search(String query, Integer topK) {}
    public record Receipt(UUID id, String status) {}
    public record Document(UUID id, String title, String status,
                           @JsonProperty("created_at") Instant createdAt) {}
    public record Hit(UUID documentId, int chunk, String title, String text, double similarity) {}
}
