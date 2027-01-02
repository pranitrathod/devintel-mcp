package io.devintel.knowledgeservice.repository;

import io.devintel.knowledgeservice.entity.OutboxEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface OutboxRepository extends JpaRepository<OutboxEntity, UUID> {

    // PostgreSQL-specific locking lets concurrent publishers skip claimed rows.
    @Query(value = """
        SELECT document_id FROM ingestion_outbox
        WHERE published_at IS NULL
        ORDER BY document_id
        LIMIT 10 FOR UPDATE SKIP LOCKED
        """, nativeQuery = true)
    List<UUID> lockPending();

    @Modifying
    @Query(value = "UPDATE ingestion_outbox SET published_at = now() WHERE document_id = :id",
        nativeQuery = true)
    int markPublished(@Param("id") UUID id);
}
