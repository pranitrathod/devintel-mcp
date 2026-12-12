package io.devintel.knowledgeservice.dao;

import java.util.List;
import java.util.UUID;
import io.devintel.knowledgeservice.dto.KnowledgeDto.*;

public interface KnowledgeDao {
    record LockedDocument(String body, String status) {}

    void insertDocument(UUID id, String title, String body);
    void enqueue(UUID id);
    List<Document> documents();
    LockedDocument lock(UUID id);
    void insertChunk(UUID id, int ordinal, String text, float[] embedding);
    void markReady(UUID id);
    List<Hit> nearest(float[] embedding, int limit);
    List<UUID> lockPending();
    void markPublished(UUID id);
    void deadLetter(String topic, int partition, long offset, String payload, String failure);
}
