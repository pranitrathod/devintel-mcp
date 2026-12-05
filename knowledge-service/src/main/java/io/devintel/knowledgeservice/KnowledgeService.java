package io.devintel.knowledgeservice;

import java.util.*;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class KnowledgeService {
    private final JdbcTemplate db;
    private final EmbeddingModel model;
    KnowledgeService(JdbcTemplate db, EmbeddingModel model) { this.db = db; this.model = model; }
    public record Hit(UUID documentId, int chunk, String title, String text, double similarity) {}

    @Transactional
    public UUID submit(String title, String body) {
        UUID id = UUID.randomUUID();
        db.update("INSERT INTO documents(id,title,body) VALUES (?,?,?)", id, title, body);
        db.update("INSERT INTO ingestion_outbox(document_id) VALUES (?)", id);
        return id;
    }
    public List<Map<String,Object>> documents() {
        return db.queryForList("SELECT id,title,status,created_at FROM documents ORDER BY created_at DESC LIMIT 200");
    }
    @Transactional
    public void index(UUID id) {
        var doc = db.queryForMap("SELECT body,status FROM documents WHERE id=? FOR UPDATE", id);
        if (!"PENDING".equals(doc.get("status"))) return; // duplicate deliveries are harmless
        var chunks = Chunker.split((String) doc.get("body"), 900, 150);
        for (int i=0; i<chunks.size(); i++) {
            String text = chunks.get(i);
            db.update("INSERT INTO chunks(document_id,ordinal,body,embedding) VALUES (?,?,?,CAST(? AS vector)) ON CONFLICT(document_id,ordinal) DO NOTHING",
                id, i, text, vector(model.embed("search_document: " + text)));
        }
        db.update("UPDATE documents SET status='READY' WHERE id=?", id);
    }
    public List<Hit> search(String query, int topK) {
        String embedding = vector(model.embed("search_query: " + query));
        return db.query("""
            SELECT c.document_id,c.ordinal,d.title,c.body,1-(c.embedding <=> CAST(? AS vector)) AS similarity
            FROM chunks c JOIN documents d ON d.id=c.document_id WHERE d.status='READY'
            ORDER BY c.embedding <=> CAST(? AS vector) LIMIT ?
            """, (rs,n) -> new Hit(rs.getObject(1, UUID.class),rs.getInt(2),rs.getString(3),rs.getString(4),rs.getDouble(5)), embedding,embedding,topK);
    }
    static String vector(float[] values) {
        if (values.length != 768) throw new IllegalStateException("Expected 768-dimensional nomic-embed-text vector");
        for (float value: values) if (!Float.isFinite(value)) throw new IllegalArgumentException("Non-finite embedding");
        return Arrays.toString(values);
    }
}