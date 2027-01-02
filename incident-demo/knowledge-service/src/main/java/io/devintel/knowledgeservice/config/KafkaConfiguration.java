package io.devintel.knowledgeservice.config;

import io.devintel.knowledgeservice.dao.KnowledgeDao;
import io.devintel.knowledgeservice.kafka.DocumentEventProducer;
import java.util.Objects;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
public class KafkaConfiguration {
    private static final int TOPIC_PARTITIONS = 3;
    private static final int LOCAL_REPLICAS = 1;
    private static final long RETRY_DELAY_MS = 3000;
    private static final long MAX_RETRIES = 2;

    @Bean
    NewTopic ingestionTopic() {
        return TopicBuilder.name(DocumentEventProducer.TOPIC)
            .partitions(TOPIC_PARTITIONS)
            .replicas(LOCAL_REPLICAS)
            .build();
    }

    @Bean
    DefaultErrorHandler errorHandler(KnowledgeDao knowledgeDao, TransactionTemplate transactions) {
        // Retry retryable failures twice after the initial attempt. If recovery is
        // needed, persist the failed record and mark its document FAILED atomically.
        return new DefaultErrorHandler((record, error) -> {
            transactions.executeWithoutResult(status -> {
                String documentId = Objects.toString(record.value(), "");
                String failureType = error.getClass().getSimpleName();
                knowledgeDao.deadLetter(record.topic(), record.partition(),
                    record.offset(), documentId, failureType);
            });
        }, new FixedBackOff(RETRY_DELAY_MS, MAX_RETRIES));
    }
}
