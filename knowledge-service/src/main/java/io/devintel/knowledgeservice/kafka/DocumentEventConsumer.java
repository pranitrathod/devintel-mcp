package io.devintel.knowledgeservice.kafka;

import io.devintel.knowledgeservice.service.KnowledgeService;
import java.util.UUID;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class DocumentEventConsumer {
    private final KnowledgeService knowledgeService;

    public DocumentEventConsumer(KnowledgeService knowledgeService) {
        this.knowledgeService = knowledgeService;
    }

    @KafkaListener(topics = DocumentEventProducer.TOPIC)
    public void consume(String documentId) {
        // The service transaction and row lock handle duplicate delivery.
        knowledgeService.index(UUID.fromString(documentId));
    }
}
