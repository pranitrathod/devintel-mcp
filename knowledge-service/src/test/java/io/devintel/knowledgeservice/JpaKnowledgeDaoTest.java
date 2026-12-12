package io.devintel.knowledgeservice;

import io.devintel.knowledgeservice.dao.JpaKnowledgeDao;
import io.devintel.knowledgeservice.entity.DocumentEntity;
import io.devintel.knowledgeservice.entity.OutboxEntity;
import io.devintel.knowledgeservice.exception.DocumentNotFoundException;
import io.devintel.knowledgeservice.repository.ChunkRepository;
import io.devintel.knowledgeservice.repository.DeadLetterRepository;
import io.devintel.knowledgeservice.repository.DocumentRepository;
import io.devintel.knowledgeservice.repository.OutboxRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class JpaKnowledgeDaoTest {
    private final DocumentRepository documents = mock(DocumentRepository.class);
    private final OutboxRepository outbox = mock(OutboxRepository.class);
    private final ChunkRepository chunks = mock(ChunkRepository.class);
    private final DeadLetterRepository deadLetters = mock(DeadLetterRepository.class);
    private final JpaKnowledgeDao dao = new JpaKnowledgeDao(documents, outbox, chunks, deadLetters);

    @Test
    void createsDocumentAndOutboxUsingJpaRepositories() {
        UUID id = UUID.randomUUID();
        dao.insertDocument(id, "Runbook", "Inspect pool usage");
        dao.enqueue(id);
        var order = inOrder(documents, outbox);
        order.verify(documents).saveAndFlush(argThat(d -> d.getId().equals(id)
            && d.getStatus().equals("PENDING") && d.getTitle().equals("Runbook")));
        order.verify(outbox).save(argThat(o -> o.getDocumentId().equals(id)
            && o.getPublishedAt() == null));
    }

    @Test
    void mapsDocumentSnapshotAndRejectsMissingDocument() {
        UUID id = UUID.randomUUID();
        when(documents.findForUpdate(id)).thenReturn(Optional.of(new DocumentEntity(id, "title", "body")));
        assertEquals("body", dao.lock(id).body());
        UUID missing = UUID.randomUUID();
        when(documents.findForUpdate(missing)).thenReturn(Optional.empty());
        assertThrows(DocumentNotFoundException.class, () -> dao.lock(missing));
    }

    @Test
    void mapsNativeVectorResultsAndValidatesEmbedding() {
        UUID id = UUID.randomUUID();
        when(chunks.findNearest(anyString(), eq(5)))
            .thenReturn(List.<Object[]>of(new Object[]{id, 2, "Runbook", "Evidence", 0.91d}));
        var hit = dao.nearest(new float[768], 5).getFirst();
        assertEquals(id, hit.documentId());
        assertEquals(2, hit.chunk());
        assertEquals(0.91d, hit.similarity(), 0.0001);
        assertThrows(IllegalStateException.class, () -> dao.nearest(new float[3], 5));
    }

    @Test
    void recordsDeadLetterAndMarksOnlyAValidDocumentIdFailed() {
        UUID id = UUID.randomUUID();
        dao.deadLetter("topic", 0, 7, id.toString(), "error");
        verify(deadLetters).insertIfAbsent("topic", 0, 7, id.toString(), "error");
        verify(documents).markFailed(id);
        dao.deadLetter("topic", 0, 8, "malformed", "error");
        verifyNoMoreInteractions(documents);
    }
}
