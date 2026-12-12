package io.devintel.aigateway.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

/** Decodes MCP text envelopes and verifies that a draft cites retrieved chunk IDs. */
public record RunbookEvidence(List<Hit> hits) {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Pattern CITATION = Pattern.compile("\\[([^\\]\\s]{1,80}#\\d+)\\]");

    public record Hit(UUID documentId, int chunk, String title, String text, double similarity) {
        String reference() {
            return documentId + "#" + chunk;
        }
    }

    public static RunbookEvidence parse(String raw) {
        try {
            List<Hit> hits = new ArrayList<>();
            JsonNode outer = JSON.readTree(raw);
            if (outer == null || !outer.isArray()) {
                throw new IllegalArgumentException("Unexpected MCP response");
            }

            for (JsonNode item : outer) {
                if (item.has("documentId")) {
                    hits.add(JSON.treeToValue(item, Hit.class));
                } else if (item.hasNonNull("text")) {
                    readTextEnvelope(item, hits);
                }
            }

            hits.removeIf(hit -> hit.documentId() == null || hit.chunk() < 0
                || hit.text() == null || hit.text().isBlank());
            return new RunbookEvidence(List.copyOf(hits));
        } catch (IOException exception) {
            throw new IllegalArgumentException("Unreadable search evidence", exception);
        }
    }

    private static void readTextEnvelope(JsonNode item, List<Hit> hits) throws IOException {
        JsonNode content = JSON.readTree(item.get("text").asText());
        if (content == null || !content.isArray()) {
            throw new IllegalArgumentException("Invalid search result");
        }
        for (JsonNode hit : content) {
            hits.add(JSON.treeToValue(hit, Hit.class));
        }
    }

    public String sources() {
        return String.join("\n\n", hits.stream()
            .map(hit -> "[" + hit.reference() + "] " + hit.title() + "\n" + hit.text())
            .toList());
    }

    public String audit(String draft) {
        List<String> cited = CITATION.matcher(draft).results()
            .map(match -> match.group(1)).distinct().toList();
        if (cited.isEmpty()) {
            return "No verifiable runbook citations. Review all claims against the evidence.";
        }

        List<String> known = hits.stream().map(Hit::reference).toList();
        if (!known.containsAll(cited)) {
            return "Unrecognized runbook reference. Do not rely on this draft.";
        }
        return "Parsed reference IDs match retrieved chunks. Factual support still needs review.";
    }
}
