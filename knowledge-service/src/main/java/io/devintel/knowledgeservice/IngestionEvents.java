package io.devintel.knowledgeservice;

import java.util.UUID;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.backoff.FixedBackOff;

@Component
class IngestionEvents {
    static final String TOPIC = "devintel.documents.requested.v1";
    private final JdbcTemplate db;
    private final KafkaTemplate<String,String> kafka;
    private final KnowledgeService knowledge;
    IngestionEvents(JdbcTemplate db, KafkaTemplate<String,String> kafka, KnowledgeService knowledge) {
        this.db=db; this.kafka=kafka; this.knowledge=knowledge;
    }
    @Scheduled(fixedDelay=2000)
    @Transactional
    public void publish() throws Exception {
        var ids = db.query("SELECT document_id FROM ingestion_outbox WHERE published_at IS NULL LIMIT 10 FOR UPDATE SKIP LOCKED", (rs,n)->rs.getObject(1,UUID.class));
        for (UUID id: ids) {
            kafka.send(TOPIC,id.toString(),id.toString()).get(10,TimeUnit.SECONDS);
            db.update("UPDATE ingestion_outbox SET published_at=now() WHERE document_id=?",id);
        }
    }
    @KafkaListener(topics=TOPIC)
    public void consume(String documentId) { knowledge.index(UUID.fromString(documentId)); }
}
@Configuration
class KafkaConfiguration {
    @Bean org.apache.kafka.clients.admin.NewTopic ingestionTopic() { return TopicBuilder.name(IngestionEvents.TOPIC).partitions(3).replicas(1).build(); }
    @Bean DefaultErrorHandler errorHandler(JdbcTemplate db, org.springframework.transaction.support.TransactionTemplate tx) {
        return new DefaultErrorHandler((record,error) -> {
            tx.executeWithoutResult(status -> {
                String payload = Objects.toString(record.value(), "");
                db.update("""
                    INSERT INTO ingestion_dead_letters(topic,partition_id,offset_id,payload,failure)
                    VALUES (?,?,?,?,?) ON CONFLICT DO NOTHING
                    """,record.topic(),record.partition(),record.offset(),payload,error.getClass().getSimpleName());
                if (payload.matches("(?i)[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}"))
                    db.update("UPDATE documents SET status='FAILED' WHERE id=? AND status='PENDING'", UUID.fromString(payload));
            });
        }, new FixedBackOff(3000L, 2));
    }
}