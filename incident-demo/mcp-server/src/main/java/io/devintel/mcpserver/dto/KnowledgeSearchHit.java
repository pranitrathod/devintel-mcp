package io.devintel.mcpserver.dto;

import java.util.UUID;

/** One retrieved chunk with its traceable document identity. */
public record KnowledgeSearchHit(UUID documentId, int chunk, String title,
                                 String text, double similarity) {}
