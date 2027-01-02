package io.devintel.knowledgeservice.kafka;

import io.devintel.knowledgeservice.service.KnowledgeService;
import java.util.UUID;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Consumes document IDs; the database remains the source of truth for document content. */
@Component
public class DocumentEventConsumer {
    private final KnowledgeService knowledgeService;

    public DocumentEventConsumer(KnowledgeService knowledgeService) {
        this.knowledgeService = knowledgeService;
    }

    @KafkaListener(topics = DocumentEventProducer.TOPIC)
    public void consume(String documentId) {
        UUID id = UUID.fromString(documentId);
        // The index transaction locks the document row and checks its status.
        // Exceptions must propagate to Kafka's retry/dead-letter handler.
        knowledgeService.index(id);
    }
}
