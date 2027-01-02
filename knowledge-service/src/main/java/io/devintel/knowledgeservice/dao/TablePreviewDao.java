package io.devintel.knowledgeservice.dao;

import jakarta.persistence.EntityManager;
import java.util.*;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Explicit projections only. Prompt text never reaches the query engine. */
@Repository
public class TablePreviewDao {
    private final EntityManager manager;

    public TablePreviewDao(EntityManager manager) {
        this.manager = manager;
    }

    public enum Table {
        document_status("SELECT status, count(*) FROM documents GROUP BY status ORDER BY status",
            "status", "documents"),
        document_chunks("""
            SELECT d.id, left(d.title,120), d.status, count(c.ordinal)
            FROM documents d LEFT JOIN chunks c ON c.document_id = d.id
            GROUP BY d.id ORDER BY d.created_at DESC, d.id
            """, "id", "title", "status", "chunks"),
        document_count("SELECT count(*) FROM documents", "row_count"),
        chunk_count("SELECT count(*) FROM chunks", "row_count"),
        outbox_count("SELECT count(*) FROM ingestion_outbox", "row_count"),
        dead_letter_count("SELECT count(*) FROM ingestion_dead_letters", "row_count"),
        documents("SELECT id, left(title, 120), status, created_at FROM documents ORDER BY created_at DESC, id",
            "id", "title", "status", "created_at"),
        chunks("SELECT document_id, ordinal, length(body) FROM chunks ORDER BY document_id, ordinal",
            "document_id", "ordinal", "characters"),
        ingestion_outbox("SELECT document_id, published_at FROM ingestion_outbox ORDER BY published_at DESC NULLS FIRST, document_id",
            "document_id", "published_at"),
        ingestion_dead_letters("SELECT topic, partition_id, offset_id, failed_at FROM ingestion_dead_letters ORDER BY failed_at DESC, topic, partition_id, offset_id",
            "topic", "partition_id", "offset_id", "failed_at");

        private final String sql;
        private final List<String> columns;

        Table(String sql, String... columns) {
            this.sql = sql;
            this.columns = List.of(columns);
        }
    }

    @Transactional(readOnly = true, timeout = 4)
    public List<Map<String,Object>> read(Table table, int limit) {
        if (limit < 1 || limit > 26) throw new IllegalArgumentException();
        List<?> rows = manager.createNativeQuery(table.sql).setMaxResults(limit).getResultList();
        return rows.stream().map(row -> {
            Object[] values = row instanceof Object[] array ? array : new Object[]{row};
            Map<String,Object> result = new LinkedHashMap<>();
            for (int i = 0; i < values.length; i++) result.put(table.columns.get(i), values[i]);
            return result;
        }).toList();
    }
}
