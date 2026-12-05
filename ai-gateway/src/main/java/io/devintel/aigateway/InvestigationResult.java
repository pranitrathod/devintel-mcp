package io.devintel.aigateway;

public record InvestigationResult(
        String answer,
        String evidence,
        String tool,
        long retrievalMs,
        long generationMs,
        String requestId
) {}
