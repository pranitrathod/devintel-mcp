package io.devintel.knowledgeservice.dao;

import io.devintel.knowledgeservice.dto.DocumentResponse;
import io.devintel.knowledgeservice.dto.SearchHitResponse;
import io.devintel.knowledgeservice.entity.DocumentEntity;
import io.devintel.knowledgeservice.entity.OutboxEntity;
import io.devintel.knowledgeservice.exception.DocumentNotFoundException;
import io.devintel.knowledgeservice.repository.ChunkRepository;
import io.devintel.knowledgeservice.repository.DeadLetterRepository;
import io.devintel.knowledgeservice.repository.DocumentRepository;
import io.devintel.knowledgeservice.repository.OutboxRepository;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

@Repository
public class JpaKnowledgeDao implements KnowledgeDao {
    private final DocumentRepository documentRepository;
    private final OutboxRepository outboxRepository;
    private final ChunkRepository chunkRepository;
    private final DeadLetterRepository deadLetterRepository;

    public JpaKnowledgeDao(DocumentRepository documentRepository,
                           OutboxRepository outboxRepository,
                           ChunkRepository chunkRepository,
                           DeadLetterRepository deadLetterRepository) {
        this.documentRepository = documentRepository;
        this.outboxRepository = outboxRepository;
        this.chunkRepository = chunkRepository;
        this.deadLetterRepository = deadLetterRepository;
    }

    @Override
    public void insertDocument(UUID id, String title, String body) {
        // Flush the parent before saving the outbox foreign key, but do not commit.
        documentRepository.saveAndFlush(new DocumentEntity(id, title, body));
    }

    @Override
    public void enqueue(UUID id) {
        outboxRepository.save(new OutboxEntity(id));
    }

    @Override
    public List<DocumentResponse> documents() {
        return documentRepository.findRecent(PageRequest.of(0, 200));
    }

    @Override
    public LockedDocument lock(UUID id) {
        DocumentEntity document = documentRepository.findForUpdate(id)
            .orElseThrow(() -> new DocumentNotFoundException(id));
        return new LockedDocument(document.getBody(), document.getStatus());
    }

    @Override
    public void insertChunk(UUID id, int ordinal, String text, float[] embedding) {
        chunkRepository.insertIfAbsent(id, ordinal, text, vector(embedding));
    }

    @Override
    public void markReady(UUID id) {
        documentRepository.markReady(id);
    }

    @Override
    public List<SearchHitResponse> nearest(float[] embedding, int limit) {
        return chunkRepository.findNearest(vector(embedding), limit).stream()
            .map(row -> new SearchHitResponse(
                UUID.fromString(row[0].toString()), ((Number) row[1]).intValue(),
                (String) row[2], (String) row[3], ((Number) row[4]).doubleValue()))
            .toList();
    }

    @Override
    public List<UUID> lockPending() {
        return outboxRepository.lockPending();
    }

    @Override
    public void markPublished(UUID id) {
        outboxRepository.markPublished(id);
    }

    @Override
    public void deadLetter(String topic, int partition, long offset, String payload, String failure) {
        deadLetterRepository.insertIfAbsent(topic, partition, offset, payload, failure);
        if (payload != null && payload.matches("(?i)[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")) {
            documentRepository.markFailed(UUID.fromString(payload));
        }
    }

    private String vector(float[] values) {
        if (values == null || values.length != 768) {
            throw new IllegalStateException("Expected a 768-dimensional embedding");
        }
        for (float value : values) {
            if (!Float.isFinite(value)) {
                throw new IllegalStateException("Embedding contains a non-finite number");
            }
        }
        return Arrays.toString(values);
    }
}
