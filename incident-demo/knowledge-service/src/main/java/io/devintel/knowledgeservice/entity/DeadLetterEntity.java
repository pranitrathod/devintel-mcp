package io.devintel.knowledgeservice.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;

@Entity
@Table(name = "ingestion_dead_letters")
@IdClass(DeadLetterEntity.Key.class)
public class DeadLetterEntity {
    @Id
    @Column(name = "topic", nullable = false, columnDefinition = "text")
    private String topic;

    @Id
    @Column(name = "partition_id", nullable = false)
    private int partitionId;

    @Id
    @Column(name = "offset_id", nullable = false)
    private long offsetId;

    @Column(name = "payload", columnDefinition = "text")
    private String payload;

    @Column(name = "failure", nullable = false, columnDefinition = "text")
    private String failure;

    @Column(name = "failed_at", nullable = false)
    private Instant failedAt;

    protected DeadLetterEntity() {}

    public String getTopic() { return topic; }
    public int getPartitionId() { return partitionId; }
    public long getOffsetId() { return offsetId; }
    public String getPayload() { return payload; }
    public String getFailure() { return failure; }
    public Instant getFailedAt() { return failedAt; }

    public static class Key implements Serializable {
        private String topic;
        private int partitionId;
        private long offsetId;

        public Key() {}

        public Key(String topic, int partitionId, long offsetId) {
            this.topic = topic;
            this.partitionId = partitionId;
            this.offsetId = offsetId;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Key key && Objects.equals(topic, key.topic)
                && partitionId == key.partitionId && offsetId == key.offsetId;
        }

        @Override
        public int hashCode() {
            return Objects.hash(topic, partitionId, offsetId);
        }
    }
}
