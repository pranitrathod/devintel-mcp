package io.devintel.aigateway;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;

/** Accepts direct search results and MCP text content envelopes. */
final class EvidenceNormalizer {

    private final ObjectMapper json;

    EvidenceNormalizer(ObjectMapper json) {
        this.json = json;
    }

    String normalize(String raw) throws JsonProcessingException {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Empty tool response");
        }
        ArrayNode hits = json.createArrayNode();
        collect(json.readTree(raw), hits, 0);
        return json.writeValueAsString(hits);
    }

    private void collect(JsonNode node, ArrayNode hits, int depth)
            throws JsonProcessingException {
        if (node == null || depth > 8 || node.isNull()) {
            throw new IllegalArgumentException("Invalid evidence envelope");
        }
        if (node.isArray()) {
            for (JsonNode item : node) {
                collect(item, hits, depth + 1);
            }
        } else if (node.isTextual()) {
            collect(json.readTree(node.asText()), hits, depth + 1);
        } else if (node.path("isError").asBoolean(false)) {
            throw new IllegalArgumentException("MCP tool returned an error");
        } else if (node.path("documentId").isTextual()
                && node.path("chunk").isIntegralNumber()
                && node.path("title").isTextual()
                && node.path("text").isTextual()
                && node.path("similarity").isNumber()) {
            if (hits.size() < 5) {
                hits.add(node);
            }
        } else if (node.hasNonNull("content")) {
            collect(node.get("content"), hits, depth + 1);
        } else if (node.hasNonNull("text")) {
            collect(node.get("text"), hits, depth + 1);
        } else if (node.hasNonNull("structuredContent")) {
            collect(node.get("structuredContent"), hits, depth + 1);
        } else {
            throw new IllegalArgumentException("Unrecognized evidence structure");
        }
    }
}
