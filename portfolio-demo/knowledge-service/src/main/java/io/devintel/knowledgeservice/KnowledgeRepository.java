package io.devintel.knowledgeservice;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class KnowledgeRepository {

    private final JdbcTemplate jdbc;

    KnowledgeRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    void insertDocument(UUID id, String title, String body) {
        jdbc.update("INSERT INTO documents(id, title, body) VALUES (?, ?, ?)",
                id, title, body);
    }

    void enqueue(UUID documentId) {
        jdbc.update("INSERT INTO ingestion_outbox(document_id) VALUES (?)", documentId);
    }

    List<Map<String, Object>> listDocuments() {
        return jdbc.queryForList("""
                SELECT id, title, status, created_at
                FROM documents
                ORDER BY created_at DESC
                LIMIT 200
                """);
    }

    PendingDocument lockDocument(UUID id) {
        return jdbc.queryForObject("""
                SELECT body, status FROM documents WHERE id = ? FOR UPDATE
                """, (row, index) -> new PendingDocument(
                row.getString("body"), row.getString("status")), id);
    }

    void insertChunk(UUID id, int ordinal, String body, String vector) {
        jdbc.update("""
                INSERT INTO chunks(document_id, ordinal, body, embedding)
                VALUES (?, ?, ?, CAST(? AS vector))
                ON CONFLICT(document_id, ordinal) DO NOTHING
                """, id, ordinal, body, vector);
    }

    void markReady(UUID id) {
        jdbc.update("UPDATE documents SET status = 'READY' WHERE id = ?", id);
    }

    List<KnowledgeService.Hit> search(String vector, int topK, double minSimilarity) {
        // Preserve the distance ORDER BY so pgvector can use a cosine HNSW index.
        return jdbc.query("""
                SELECT c.document_id, c.ordinal, d.title, c.body,
                       1 - (c.embedding <=> CAST(? AS vector)) AS similarity
                FROM chunks c
                JOIN documents d ON d.id = c.document_id
                WHERE d.status = 'READY'
                  AND (c.embedding <=> CAST(? AS vector)) <= ?
                ORDER BY c.embedding <=> CAST(? AS vector)
                LIMIT ?
                """, (row, index) -> new KnowledgeService.Hit(
                row.getObject("document_id", UUID.class),
                row.getInt("ordinal"), row.getString("title"),
                row.getString("body"), row.getDouble("similarity")),
                vector, vector, 1 - minSimilarity, vector, topK);
    }

    record PendingDocument(String body, String status) {}
}
