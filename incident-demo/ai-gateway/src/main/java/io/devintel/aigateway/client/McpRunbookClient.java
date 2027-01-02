package io.devintel.aigateway.client;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Arrays;
import java.util.Map;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Discovers the real MCP search tool and decodes its response. */
@Component
@Profile("!demo")
public class McpRunbookClient {
    private final ToolCallbackProvider tools;
    private final ObjectMapper mapper;

    public McpRunbookClient(ToolCallbackProvider tools, ObjectMapper mapper) {
        this.tools = tools;
        this.mapper = mapper;
    }

    public record Retrieval(String tool, RunbookEvidence evidence) {}

    public Retrieval retrieve(String question) {
        ToolCallback tool = Arrays.stream(tools.getToolCallbacks())
            .filter(callback -> callback.getToolDefinition().name().endsWith("search_documents"))
            .findFirst()
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "MCP search tool unavailable"));

        String arguments;
        try {
            arguments = mapper.writeValueAsString(Map.of("query", question));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to encode MCP arguments", exception);
        }

        try {
            RunbookEvidence evidence = RunbookEvidence.parse(tool.call(arguments));
            return new Retrieval(tool.getToolDefinition().name(), evidence);
        } catch (RuntimeException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Search failed", exception);
        }
    }
}
