package io.devintel.knowledgeservice.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ingestion_outbox")
public class OutboxEntity {
    @Id
    @Column(name = "document_id", nullable = false)
    private UUID documentId;

    @Column(name = "published_at")
    private Instant publishedAt;

    protected OutboxEntity() {}

    public OutboxEntity(UUID documentId) {
        this.documentId = documentId;
    }

    public UUID getDocumentId() { return documentId; }
    public Instant getPublishedAt() { return publishedAt; }
}
