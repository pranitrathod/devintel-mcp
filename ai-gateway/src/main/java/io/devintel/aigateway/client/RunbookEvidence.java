package io.devintel.aigateway.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.*;
import java.util.regex.Pattern;

/** Decode the MCP text envelope and retain only typed search hits. */
public record RunbookEvidence(List<Hit> hits) {
    public record Hit(UUID documentId, int chunk, String title, String text, double similarity) {
        String ref(){return documentId+"#"+chunk;}
    }
    private static final ObjectMapper JSON=new ObjectMapper();
    private static final Pattern CITATION=Pattern.compile("\\[([^\\]\\s]{1,80}#\\d+)\\]");

    public static RunbookEvidence parse(String raw) {
        try {
            List<Hit> hits=new ArrayList<>();
            JsonNode outer=JSON.readTree(raw);
            if(!outer.isArray()) throw new IllegalArgumentException("Unexpected MCP response");
            for(JsonNode item:outer) {
                if(item.has("documentId")) hits.add(JSON.treeToValue(item,Hit.class));
                else if(item.hasNonNull("text")) {
                    JsonNode content=JSON.readTree(item.get("text").asText());
                    if(!content.isArray()) throw new IllegalArgumentException("Invalid search result");
                    for(JsonNode hit:content) hits.add(JSON.treeToValue(hit,Hit.class));
                }
            }
            hits.removeIf(h->h.documentId()==null||h.chunk()<0||h.text()==null||h.text().isBlank());
            return new RunbookEvidence(List.copyOf(hits));
        } catch(IOException ex){throw new IllegalArgumentException("Unreadable search evidence",ex);}
    }

    public String sources(){
        return String.join("\n\n",hits.stream().map(h->"["+h.ref()+"] "+h.title()+"\n"+h.text()).toList());
    }

    public String audit(String draft) {
        var cited=CITATION.matcher(draft).results().map(m->m.group(1)).distinct().toList();
        if(cited.isEmpty())return "No verifiable runbook citations. Review all claims against the evidence.";
        var known=hits.stream().map(Hit::ref).toList();
        if(!known.containsAll(cited))return "Unrecognized runbook reference. Do not rely on this draft.";
        return "Parsed reference IDs match retrieved chunks. Factual support still needs review.";
    }
}
