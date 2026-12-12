package io.devintel.knowledgeservice.kafka;

import io.devintel.knowledgeservice.dao.KnowledgeDao;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class DocumentEventProducer {
    public static final String TOPIC = "devintel.documents.requested.v1";

    private final KnowledgeDao dao;
    private final KafkaTemplate<String, String> kafka;

    public DocumentEventProducer(KnowledgeDao dao, KafkaTemplate<String, String> kafka) {
        this.dao = dao;
        this.kafka = kafka;
    }

    // Publish committed outbox rows; a retry may redeliver an acknowledged ID.
    @Scheduled(fixedDelay = 2000)
    @Transactional(rollbackFor = Exception.class)
    public void publish() throws Exception {
        for (UUID id : dao.lockPending()) {
            String documentId = id.toString();
            try {
                kafka.send(TOPIC, documentId, documentId).get(10, TimeUnit.SECONDS);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw exception;
            }
            dao.markPublished(id);
        }
    }
}
