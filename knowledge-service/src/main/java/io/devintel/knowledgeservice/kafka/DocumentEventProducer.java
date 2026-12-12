package io.devintel.knowledgeservice.kafka;

import io.devintel.knowledgeservice.dao.KnowledgeDao;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Relays committed outbox records to Kafka. Delivery is at least once, not exactly once. */
@Component
public class DocumentEventProducer {
    public static final String TOPIC = "devintel.documents.requested.v1";
    private static final int ACK_TIMEOUT_SECONDS = 10;

    private final KnowledgeDao knowledgeDao;
    private final KafkaTemplate<String, String> kafkaTemplate;

    public DocumentEventProducer(KnowledgeDao knowledgeDao,
                                 KafkaTemplate<String, String> kafkaTemplate) {
        this.knowledgeDao = knowledgeDao;
        this.kafkaTemplate = kafkaTemplate;
    }

    @Scheduled(fixedDelay = 2000)
    @Transactional(rollbackFor = Exception.class)
    public void publish() throws InterruptedException, ExecutionException, TimeoutException {
        // SKIP LOCKED in the outbox repository lets concurrent relays claim different rows.
        for (UUID documentId : knowledgeDao.lockPending()) {
            sendAndWaitForAcknowledgement(documentId);

            // Only mark published after the broker acknowledges the message.
            // A crash before this transaction commits can cause a duplicate delivery.
            knowledgeDao.markPublished(documentId);
        }
    }

    private void sendAndWaitForAcknowledgement(UUID documentId)
            throws InterruptedException, ExecutionException, TimeoutException {
        String key = documentId.toString();
        try {
            kafkaTemplate.send(TOPIC, key, key).get(ACK_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw exception;
        }
    }
}
