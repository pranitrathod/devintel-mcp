package io.devintel.knowledgeservice.dto;

import java.util.UUID;

public record SearchHitResponse(UUID documentId, int chunk, String title, String text, double similarity) {}
