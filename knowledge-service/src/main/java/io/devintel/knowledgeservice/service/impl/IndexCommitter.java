package io.devintel.knowledgeservice.service.impl;

import io.devintel.knowledgeservice.dao.KnowledgeDao;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The write transaction begins only once the vectors are ready. */
@Service
public class IndexCommitter {
    public record Chunk(String text, float[] embedding) {}

    private final KnowledgeDao dao;

    public IndexCommitter(KnowledgeDao dao) {
        this.dao = dao;
    }

    @Transactional
    public void publish(UUID id, String expectedBody, List<Chunk> chunks) {
        var current = dao.lock(id);
        if (!"PENDING".equals(current.status())) return;
        if (!current.body().equals(expectedBody)) {
            throw new IllegalStateException("Document changed while preparing the index");
        }
        for (int ordinal = 0; ordinal < chunks.size(); ordinal++) {
            Chunk chunk = chunks.get(ordinal);
            dao.insertChunk(id, ordinal, chunk.text(), chunk.embedding());
        }
        dao.markReady(id);
    }
}
