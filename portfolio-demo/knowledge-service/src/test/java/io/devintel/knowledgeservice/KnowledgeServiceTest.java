package io.devintel.knowledgeservice;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ai.embedding.EmbeddingModel;
import static org.mockito.Mockito.*;

class KnowledgeServiceTest {

    private final KnowledgeRepository repository = mock(KnowledgeRepository.class);
    private final EmbeddingModel embeddings = mock(EmbeddingModel.class);
    private final KnowledgeService service = new KnowledgeService(repository, embeddings);

    @Test
    void redeliveryDoesNotReembedCompletedDocument() {
        UUID id = UUID.randomUUID();
        when(repository.lockDocument(id))
                .thenReturn(new KnowledgeRepository.PendingDocument("Runbook", "READY"));

        service.index(id);

        verify(repository).lockDocument(id);
        verifyNoMoreInteractions(repository);
        verifyNoInteractions(embeddings);
    }

    @Test
    void indexesPendingDocumentBeforeMarkingReady() {
        UUID id = UUID.randomUUID();
        when(repository.lockDocument(id))
                .thenReturn(new KnowledgeRepository.PendingDocument("Runbook", "PENDING"));
        float[] vector = new float[768];
        vector[0] = 1;
        when(embeddings.embed("search_document: Runbook")).thenReturn(vector);

        service.index(id);

        var order = inOrder(repository);
        order.verify(repository).lockDocument(id);
        order.verify(repository).insertChunk(eq(id), eq(0), eq("Runbook"), anyString());
        order.verify(repository).markReady(id);
    }
}
