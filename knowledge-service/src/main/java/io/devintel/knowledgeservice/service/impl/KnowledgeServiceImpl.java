package io.devintel.knowledgeservice.service.impl;

import io.devintel.knowledgeservice.Chunker;
import io.devintel.knowledgeservice.service.KnowledgeService;
import io.devintel.knowledgeservice.exception.InvalidKnowledgeRequestException;
import io.devintel.knowledgeservice.exception.EmbeddingUnavailableException;

import java.util.List;
import java.util.UUID;
import io.devintel.knowledgeservice.dao.KnowledgeDao;
import io.devintel.knowledgeservice.dto.UploadDocumentRequest;
import io.devintel.knowledgeservice.dto.DocumentReceipt;
import io.devintel.knowledgeservice.dto.DocumentResponse;
import io.devintel.knowledgeservice.dto.SearchRequest;
import io.devintel.knowledgeservice.dto.SearchHitResponse;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class KnowledgeServiceImpl implements KnowledgeService {
    private final KnowledgeDao knowledgeDao;
    private final EmbeddingModel model;

    public KnowledgeServiceImpl(KnowledgeDao dao, EmbeddingModel model) {
        this.knowledgeDao = dao;
        this.model = model;
    }

    @Override
    @Transactional
    public DocumentReceipt submit(UploadDocumentRequest upload) {
        if (upload == null) {
            throw new InvalidKnowledgeRequestException("Upload request is required");
        }
        requireText(upload.title(), "title", 200);
        requireText(upload.text(), "text", 50000);
        UUID id = UUID.randomUUID();
        knowledgeDao.insertDocument(id, upload.title(), upload.text());
        knowledgeDao.enqueue(id);
        return new DocumentReceipt(id, "PENDING");
    }

    @Override
    public List<DocumentResponse> documents() {
        return knowledgeDao.documents();
    }

    @Override
    @Transactional
    public void index(UUID id) {
        var doc = knowledgeDao.lock(id);
        if (!"PENDING".equals(doc.status())) {
            return;
        }
        var chunks = Chunker.split(doc.body(), 900, 150);
        for (int i = 0; i < chunks.size(); i++) {
            String text = chunks.get(i);
            knowledgeDao.insertChunk(id, i, text, embed("search_document: " + text));
        }
        knowledgeDao.markReady(id);
    }

    @Override
    public List<SearchHitResponse> search(SearchRequest search) {
        if (search == null) {
            throw new InvalidKnowledgeRequestException("Search request is required");
        }
        requireText(search.query(), "query", 2000);
        int limit = search.topK() == null ? 5 : search.topK();
        if (limit < 1 || limit > 10) {
            throw new InvalidKnowledgeRequestException("topK must be between 1 and 10");
        }
        return knowledgeDao.nearest(embed("search_query: " + search.query()), limit);
    }

    private float[] embed(String text) {
        try {
            return model.embed(text);
        } catch (RuntimeException exception) {
            // Translate only failures at the external model boundary. Kafka still sees a failure.
            throw new EmbeddingUnavailableException(exception);
        }
    }

    private void requireText(String value, String field, int limit) {
        if (value == null || value.isBlank() || value.length() > limit) {
            throw new InvalidKnowledgeRequestException(field + " must be nonblank and at most " + limit + " characters");
        }
    }
}
