package io.devintel.knowledgeservice;

import io.devintel.knowledgeservice.dao.KnowledgeDao;
import io.devintel.knowledgeservice.dto.KnowledgeDto.Search;
import io.devintel.knowledgeservice.dto.KnowledgeDto.Upload;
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
        service = new KnowledgeServiceImpl(dao, model);
    }

    @Test
    void rejectsMissingOrInvalidUploadBeforeWriting() {
        assertThrows(IllegalArgumentException.class, () -> service.submit(null));
        assertThrows(IllegalArgumentException.class, () -> service.submit(new Upload(" ", "body")));
        assertThrows(IllegalArgumentException.class, () -> service.submit(new Upload("title", "")));
        verifyNoInteractions(dao, model);
    }

    @Test
    void rejectsMissingOrInvalidSearchBeforeEmbedding() {
        assertThrows(IllegalArgumentException.class, () -> service.search(null));
        assertThrows(IllegalArgumentException.class, () -> service.search(new Search(" ", 5)));
        verifyNoInteractions(dao, model);
    }

    @Test
    void validUploadWritesDocumentBeforeOutboxAndReturnsPendingReceipt() {
        var receipt = service.submit(new Upload("Runbook", "Check database pool pressure."));
        assertEquals("PENDING", receipt.status());
        assertNotNull(receipt.id());
        var order = inOrder(dao);
        order.verify(dao).insertDocument(receipt.id(), "Runbook", "Check database pool pressure.");
        order.verify(dao).enqueue(receipt.id());
        verifyNoInteractions(model);
    }
}
