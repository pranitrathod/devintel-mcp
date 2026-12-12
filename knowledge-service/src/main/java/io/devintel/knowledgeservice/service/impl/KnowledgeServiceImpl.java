package io.devintel.knowledgeservice.service.impl;

import io.devintel.knowledgeservice.Chunker;
import io.devintel.knowledgeservice.service.KnowledgeService;
import io.devintel.knowledgeservice.exception.InvalidKnowledgeRequestException;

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
    private final KnowledgeDao dao;
    private final EmbeddingModel model;

    public KnowledgeServiceImpl(KnowledgeDao dao, EmbeddingModel model) {
        this.dao = dao;
        this.model = model;
    }

    @Override
    @Transactional
    public DocumentReceipt submit(UploadDocumentRequest upload) {
        if (upload == null) {
            throw new InvalidKnowledgeRequestException("UploadDocumentRequest request is required");
        }
        requireText(upload.title(), "title", 200);
        requireText(upload.text(), "text", 50000);
        UUID id = UUID.randomUUID();
        dao.insertDocument(id, upload.title(), upload.text());
        dao.enqueue(id);
        return new DocumentReceipt(id, "PENDING");
    }

    @Override
    public List<DocumentResponse> documents() {
        return dao.documents();
    }

    @Override
    @Transactional
    public void index(UUID id) {
        var doc = dao.lock(id);
        if (!"PENDING".equals(doc.status())) {
            return;
        }
        var chunks = Chunker.split(doc.body(), 900, 150);
        for (int i = 0; i < chunks.size(); i++) {
            String text = chunks.get(i);
            dao.insertChunk(id, i, text, model.embed("search_document: " + text));
        }
        dao.markReady(id);
    }

    @Override
    public List<SearchHitResponse> search(SearchRequest search) {
        if (search == null) {
            throw new InvalidKnowledgeRequestException("SearchRequest request is required");
        }
        requireText(search.query(), "query", 2000);
        int limit = search.topK() == null ? 5 : Math.clamp(search.topK(), 1, 10);
        return dao.nearest(model.embed("search_query: " + search.query()), limit);
    }

    private void requireText(String value, String field, int limit) {
        if (value == null || value.isBlank() || value.length() > limit) {
            throw new InvalidKnowledgeRequestException(field + " must be nonblank and at most " + limit + " characters");
        }
    }
}
