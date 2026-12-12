package io.devintel.knowledgeservice;

import io.devintel.knowledgeservice.dao.KnowledgeDao;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.backoff.FixedBackOff;

@Component
class IngestionEvents {
    static final String TOPIC = "devintel.documents.requested.v1";

    private final KnowledgeDao db;
    private final KafkaTemplate<String, String> kafka;
    private final KnowledgeService knowledge;

    IngestionEvents(KnowledgeDao db, KafkaTemplate<String, String> kafka,
                    KnowledgeService knowledge) {
        this.db = db;
        this.kafka = kafka;
        this.knowledge = knowledge;
    }

    // Publish only committed outbox rows. A retry may deliver the same ID again.
    @Scheduled(fixedDelay = 2000)
    @Transactional(rollbackFor = Exception.class)
    public void publish() throws Exception {
        for (UUID id : db.lockPending()) {
            String documentId = id.toString();
            try {
                kafka.send(TOPIC, documentId, documentId).get(10, TimeUnit.SECONDS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw interrupted;
            }
            // Do not mark an event published until Kafka acknowledges it.
            db.markPublished(id);
        }
    }

    // The service transaction and document lock make repeat delivery safe.
    @KafkaListener(topics = TOPIC)
    public void consume(String documentId) {
        knowledge.index(UUID.fromString(documentId));
    }
}

@Configuration
class KafkaConfiguration {
    @Bean
    NewTopic ingestionTopic() {
        return TopicBuilder.name(IngestionEvents.TOPIC)
            .partitions(3)
            .replicas(1)
            .build();
    }

    @Bean
    DefaultErrorHandler errorHandler(KnowledgeDao db, TransactionTemplate tx) {
        // Two retries, then persist the failed record and document state atomically.
        return new DefaultErrorHandler((record, error) -> {
            tx.executeWithoutResult(status -> {
                String payload = Objects.toString(record.value(), "");
                db.deadLetter(record.topic(), record.partition(), record.offset(),
                    payload, error.getClass().getSimpleName());
            });
        }, new FixedBackOff(3000L, 2));
    }
}
