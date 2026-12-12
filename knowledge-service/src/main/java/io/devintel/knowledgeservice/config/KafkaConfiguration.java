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
    @Bean
    NewTopic ingestionTopic() {
        return TopicBuilder.name(DocumentEventProducer.TOPIC)
            .partitions(3)
            .replicas(1)
            .build();
    }

    @Bean
    DefaultErrorHandler errorHandler(KnowledgeDao dao, TransactionTemplate tx) {
        // Retry twice, then store the failed record and update document status.
        return new DefaultErrorHandler((record, error) -> {
            tx.executeWithoutResult(status -> {
                String payload = Objects.toString(record.value(), "");
                dao.deadLetter(record.topic(), record.partition(), record.offset(),
                    payload, error.getClass().getSimpleName());
            });
        }, new FixedBackOff(3000L, 2));
    }
}
