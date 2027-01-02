package io.devintel.mcpserver.exception;

/** Safe message for MCP callers; the original failure remains attached internally. */
public class KnowledgeServiceUnavailableException extends RuntimeException {
    public KnowledgeServiceUnavailableException(Throwable cause) {
        super("Knowledge service is temporarily unavailable", cause);
    }
}
