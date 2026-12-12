package io.devintel.knowledgeservice.repository;

import io.devintel.knowledgeservice.dto.DocumentResponse;
import io.devintel.knowledgeservice.entity.DocumentEntity;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface DocumentRepository extends JpaRepository<DocumentEntity, UUID> {

    @Query("""
        SELECT new io.devintel.knowledgeservice.dto.DocumentResponse(
            d.id, d.title, d.status, d.createdAt)
        FROM DocumentEntity d ORDER BY d.createdAt DESC
        """)
    List<DocumentResponse> findRecent(Pageable pageable);

    // Hold the document lock until indexing commits or rolls back.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT d FROM DocumentEntity d WHERE d.id = :id")
    Optional<DocumentEntity> findForUpdate(@Param("id") UUID id);

    @Modifying
    @Query("UPDATE DocumentEntity d SET d.status = 'READY' WHERE d.id = :id")
    int markReady(@Param("id") UUID id);

    @Modifying
    @Query("UPDATE DocumentEntity d SET d.status = 'FAILED' WHERE d.id = :id AND d.status = 'PENDING'")
    int markFailed(@Param("id") UUID id);
}
