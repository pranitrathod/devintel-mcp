package io.devintel.mcpserver.config;

import io.devintel.mcpserver.tool.KnowledgeTools;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Registers the tool methods with Spring AI's MCP server. */
@Configuration
public class ToolConfiguration {
    @Bean
    ToolCallbackProvider knowledgeToolProvider(KnowledgeTools tools) {
        return MethodToolCallbackProvider.builder().toolObjects(tools).build();
    }
}
