package io.devintel.knowledgeservice;

import io.devintel.knowledgeservice.dao.KnowledgeDao;
import io.devintel.knowledgeservice.dao.KnowledgeDao.DocumentSnapshot;
import io.devintel.knowledgeservice.dto.SearchRequest;
import io.devintel.knowledgeservice.exception.EmbeddingUnavailableException;
import io.devintel.knowledgeservice.exception.InvalidKnowledgeRequestException;
import io.devintel.knowledgeservice.service.impl.KnowledgeServiceImpl;
import io.devintel.knowledgeservice.service.impl.IndexCommitter;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ai.embedding.EmbeddingModel;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class KnowledgeIndexingTest {
    private final KnowledgeDao dao = mock(KnowledgeDao.class);
    private final EmbeddingModel model = mock(EmbeddingModel.class);
    private final KnowledgeServiceImpl service = new KnowledgeServiceImpl(dao, model, new IndexCommitter(dao));
    private final UUID documentId = UUID.randomUUID();

    @Test
    void pendingDocumentIsIndexedBeforeReadyTransition() {
        String body = "Inspect active Hikari connections";
        float[] embedding = new float[768];
        when(dao.read(documentId)).thenReturn(new DocumentSnapshot(body, "PENDING"));
        when(dao.lock(documentId)).thenReturn(new DocumentSnapshot(body, "PENDING"));
        when(model.embed("search_document: " + body)).thenReturn(embedding);

        service.index(documentId);

        var order = inOrder(dao, model);
        order.verify(dao).read(documentId);
        order.verify(model).embed("search_document: " + body);
        order.verify(dao).lock(documentId);
        order.verify(dao).insertChunk(documentId, 0, body, embedding);
        order.verify(dao).markReady(documentId);
    }

    @Test
    void repeatedDeliveryDoesNotReindexReadyDocument() {
        when(dao.read(documentId)).thenReturn(new DocumentSnapshot("runbook", "READY"));
        service.index(documentId);
        verify(dao).read(documentId);
        verifyNoMoreInteractions(dao);
        verifyNoInteractions(model);
    }

    @Test
    void embeddingFailurePropagatesWithoutMarkingDocumentReady() {
        when(dao.read(documentId)).thenReturn(new DocumentSnapshot("runbook", "PENDING"));
        when(model.embed("search_document: runbook")).thenThrow(new IllegalStateException("model down"));

        assertThrows(EmbeddingUnavailableException.class, () -> service.index(documentId));

        verify(dao).read(documentId);
        verifyNoMoreInteractions(dao);
    }

    @Test
    void searchUsesQueryEmbeddingAndDefaultLimit() {
        float[] embedding = new float[768];
        when(model.embed("search_query: pool pressure")).thenReturn(embedding);
        when(dao.nearest(embedding, 5)).thenReturn(List.of());

        assertTrue(service.search(new SearchRequest("pool pressure", null)).isEmpty());
        verify(dao).nearest(embedding, 5);
    }

    @Test
    void invalidSearchLimitIsRejectedBeforeModelCall() {
        assertThrows(InvalidKnowledgeRequestException.class,
            () -> service.search(new SearchRequest("pool pressure", 11)));
        verifyNoInteractions(model, dao);
    }

    @Test
    void duplicateFinishingAfterAnotherWorkerDiscardsPreparedChunks() {
        when(dao.read(documentId)).thenReturn(new DocumentSnapshot("text", "PENDING"));
        when(dao.lock(documentId)).thenReturn(new DocumentSnapshot("text", "READY"));
        service.index(documentId);
        verify(dao, never()).insertChunk(any(), anyInt(), any(), any());
        verify(dao, never()).markReady(any());
    }
}
