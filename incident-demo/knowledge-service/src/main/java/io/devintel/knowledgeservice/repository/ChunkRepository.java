package io.devintel.knowledgeservice.repository;

import io.devintel.knowledgeservice.entity.ChunkEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ChunkRepository extends JpaRepository<ChunkEntity, ChunkEntity.Key> {

    // A repeated Kafka delivery must never create another copy of a chunk.
    @Modifying
    @Query(value = """
        INSERT INTO chunks(document_id, ordinal, body, embedding)
        VALUES (:id, :ordinal, :body, CAST(:embedding AS vector))
        ON CONFLICT(document_id, ordinal) DO NOTHING
        """, nativeQuery = true)
    int insertIfAbsent(@Param("id") UUID id, @Param("ordinal") int ordinal,
                       @Param("body") String body, @Param("embedding") String embedding);

    // Keep the pgvector distance operator visible and use the HNSW cosine index.
    @Query(value = """
        SELECT c.document_id, c.ordinal, d.title, c.body,
               1 - (c.embedding <=> CAST(:embedding AS vector)) AS similarity
        FROM chunks c
        JOIN documents d ON d.id = c.document_id
        WHERE d.status = 'READY'
        ORDER BY c.embedding <=> CAST(:embedding AS vector)
        LIMIT :maxResults
        """, nativeQuery = true)
    List<Object[]> findNearest(@Param("embedding") String embedding,
                               @Param("maxResults") int maxResults);
}
