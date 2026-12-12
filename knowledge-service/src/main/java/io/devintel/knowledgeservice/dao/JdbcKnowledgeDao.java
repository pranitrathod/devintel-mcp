package io.devintel.knowledgeservice.dao;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import io.devintel.knowledgeservice.dto.KnowledgeDto.*;

@Repository
public class JdbcKnowledgeDao implements KnowledgeDao {
    private final JdbcTemplate db;

    public JdbcKnowledgeDao(JdbcTemplate db) {
        this.db = db;
    }

    @Override
    public void insertDocument(UUID id, String title, String body) {
        db.update("INSERT INTO documents(id,title,body) VALUES (?,?,?)", id, title, body);
    }

    @Override
    public void enqueue(UUID id) {
        db.update("INSERT INTO ingestion_outbox(document_id) VALUES (?)", id);
    }

    @Override
    public List<Document> documents() {
        return db.query("""
            SELECT id, title, status, created_at FROM documents ORDER BY created_at DESC LIMIT 200
            """, (rs, n) -> new Document(rs.getObject(1, UUID.class), rs.getString(2),
                rs.getString(3), rs.getTimestamp(4).toInstant()));
    }

    @Override
    public LockedDocument lock(UUID id) {
        return db.queryForObject("SELECT body, status FROM documents WHERE id=? FOR UPDATE",
            (rs, n) -> new LockedDocument(rs.getString(1), rs.getString(2)), id);
    }

    @Override
    public void insertChunk(UUID id, int ordinal, String text, float[] embedding) {
        db.update("""
            INSERT INTO chunks(document_id,ordinal,body,embedding) VALUES (?,?,?,CAST(? AS vector))
            ON CONFLICT(document_id,ordinal) DO NOTHING
            """, id, ordinal, text, vector(embedding));
    }

    @Override
    public void markReady(UUID id) {
        db.update("UPDATE documents SET status='READY' WHERE id=?", id);
    }

    @Override
    public List<Hit> nearest(float[] embedding, int limit) {
        String value = vector(embedding);
        return db.query("""
            SELECT c.document_id,c.ordinal,d.title,c.body,1-(c.embedding <=> CAST(? AS vector)) AS similarity
            FROM chunks c JOIN documents d ON d.id=c.document_id WHERE d.status='READY'
            ORDER BY c.embedding <=> CAST(? AS vector) LIMIT ?
            """, (rs, n) -> new Hit(rs.getObject(1, UUID.class), rs.getInt(2), rs.getString(3),
                rs.getString(4), rs.getDouble(5)), value, value, limit);
    }

    @Override
    public List<UUID> lockPending() {
        return db.query("""
            SELECT document_id FROM ingestion_outbox WHERE published_at IS NULL LIMIT 10 FOR UPDATE SKIP LOCKED
            """, (rs, n) -> rs.getObject(1, UUID.class));
    }

    @Override
    public void markPublished(UUID id) {
        db.update("UPDATE ingestion_outbox SET published_at=now() WHERE document_id=?", id);
    }

    @Override
    public void deadLetter(String topic, int partition, long offset, String payload, String failure) {
        db.update("""
            INSERT INTO ingestion_dead_letters(topic,partition_id,offset_id,payload,failure)
            VALUES (?,?,?,?,?) ON CONFLICT DO NOTHING
            """, topic, partition, offset, payload, failure);
        if (payload.matches("(?i)[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}"))
            db.update("UPDATE documents SET status='FAILED' WHERE id=? AND status='PENDING'", UUID.fromString(payload));
    }

    private String vector(float[] values) {
        if (values.length != 768) throw new IllegalStateException("Unexpected embedding dimension");
        for (float value : values) if (!Float.isFinite(value)) throw new IllegalStateException("Non-finite embedding");
        return Arrays.toString(values);
    }
}
