package io.devintel.aigateway;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Arrays;
import java.util.Map;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
class McpKnowledgeClient {

    private final ToolCallbackProvider tools;
    private final ObjectMapper json;
    private final EvidenceNormalizer normalizer;

    McpKnowledgeClient(ToolCallbackProvider tools, ObjectMapper json) {
        this.tools = tools;
        this.json = json;
        this.normalizer = new EvidenceNormalizer(json);
    }

    Retrieval search(String question) {
        ToolCallback tool = Arrays.stream(tools.getToolCallbacks())
                .filter(candidate -> candidate.getToolDefinition().name().endsWith("search_documents"))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.SERVICE_UNAVAILABLE, "MCP search tool unavailable"));
        try {
            String arguments = json.writeValueAsString(Map.of("query", question));
            String evidence = normalizer.normalize(tool.call(arguments));
            return new Retrieval(tool.getToolDefinition().name(), evidence);
        } catch (JsonProcessingException | RuntimeException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Knowledge retrieval failed. Please retry.", exception);
        }
    }

    record Retrieval(String toolName, String evidence) {}
}
