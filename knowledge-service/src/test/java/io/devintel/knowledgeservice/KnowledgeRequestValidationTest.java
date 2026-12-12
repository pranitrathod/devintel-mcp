package io.devintel.knowledgeservice;

import io.devintel.knowledgeservice.dao.KnowledgeDao;
import io.devintel.knowledgeservice.dto.SearchRequest;
import io.devintel.knowledgeservice.dto.UploadDocumentRequest;
import io.devintel.knowledgeservice.service.impl.KnowledgeServiceImpl;
import io.devintel.knowledgeservice.service.impl.IndexCommitter;
import io.devintel.knowledgeservice.exception.InvalidKnowledgeRequestException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.embedding.EmbeddingModel;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class KnowledgeRequestValidationTest {
    private KnowledgeDao dao;
    private EmbeddingModel model;
    private KnowledgeServiceImpl service;

    @BeforeEach
    void setUp() {
        dao = mock(KnowledgeDao.class);
        model = mock(EmbeddingModel.class);
        service = new KnowledgeServiceImpl(dao, model, new IndexCommitter(dao));
    }

    @Test
    void rejectsMissingOrInvalidUploadBeforeWriting() {
        assertThrows(InvalidKnowledgeRequestException.class, () -> service.submit(null));
        assertThrows(InvalidKnowledgeRequestException.class, () -> service.submit(new UploadDocumentRequest(" ", "body")));
        assertThrows(InvalidKnowledgeRequestException.class, () -> service.submit(new UploadDocumentRequest("title", "")));
        verifyNoInteractions(dao, model);
    }

    @Test
    void rejectsMissingOrInvalidSearchBeforeEmbedding() {
        assertThrows(InvalidKnowledgeRequestException.class, () -> service.search(null));
        assertThrows(InvalidKnowledgeRequestException.class, () -> service.search(new SearchRequest(" ", 5)));
        verifyNoInteractions(dao, model);
    }

    @Test
    void validUploadWritesDocumentBeforeOutboxAndReturnsPendingReceipt() {
        var receipt = service.submit(new UploadDocumentRequest("Runbook", "Check database pool pressure."));
        assertEquals("PENDING", receipt.status());
        assertNotNull(receipt.id());
        var order = inOrder(dao);
        order.verify(dao).insertDocument(receipt.id(), "Runbook", "Check database pool pressure.");
        order.verify(dao).enqueue(receipt.id());
        verifyNoInteractions(model);
    }
}
