package io.devintel.knowledgeservice.dao;

import java.util.List;
import java.util.UUID;
import io.devintel.knowledgeservice.dto.DocumentResponse;
import io.devintel.knowledgeservice.dto.SearchHitResponse;

public interface KnowledgeDao {
    record DocumentSnapshot(String body, String status) {}

    void insertDocument(UUID id, String title, String body);
    void enqueue(UUID id);
    List<DocumentResponse> documents();
    DocumentSnapshot read(UUID id);
    DocumentSnapshot lock(UUID id);
    void insertChunk(UUID id, int ordinal, String text, float[] embedding);
    void markReady(UUID id);
    List<SearchHitResponse> nearest(float[] embedding, int limit);
    List<UUID> lockPending();
    void markPublished(UUID id);
    void deadLetter(String topic, int partition, long offset, String payload, String failure);
}
