package io.devintel.mcpserver.dto;

/** JSON contract of the knowledge-service search endpoint. */
public record KnowledgeSearchRequest(String query, int topK) {}
