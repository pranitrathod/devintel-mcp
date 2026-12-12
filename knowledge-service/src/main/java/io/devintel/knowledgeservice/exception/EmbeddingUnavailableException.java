package io.devintel.knowledgeservice.exception;

public class EmbeddingUnavailableException extends RuntimeException {
    public EmbeddingUnavailableException(Throwable cause) {
        super("Embedding model unavailable", cause);
    }
}
