package io.devintel.knowledgeservice.exception;

public class InvalidKnowledgeRequestException extends IllegalArgumentException {
    public InvalidKnowledgeRequestException(String message) {
        super(message);
    }
}
