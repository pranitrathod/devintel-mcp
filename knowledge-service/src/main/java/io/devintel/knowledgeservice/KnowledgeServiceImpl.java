package io.devintel.knowledgeservice;

import java.util.List;
import java.util.UUID;
import io.devintel.knowledgeservice.dao.KnowledgeDao;
import io.devintel.knowledgeservice.dto.KnowledgeDto.*;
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
    public Receipt submit(Upload upload) {
        if (upload == null) {
            throw new IllegalArgumentException("Upload request is required");
        }
        requireText(upload.title(), 200);
        requireText(upload.text(), 50000);
        UUID id = UUID.randomUUID();
        dao.insertDocument(id, upload.title(), upload.text());
        dao.enqueue(id);
        return new Receipt(id, "PENDING");
    }

    @Override
    public List<Document> documents() {
        return dao.documents();
    }

    @Override
    @Transactional
    public void index(UUID id) {
        var doc = dao.lock(id);
        if (!"PENDING".equals(doc.status())) return;
        var chunks = Chunker.split(doc.body(), 900, 150);
        for (int i = 0; i < chunks.size(); i++) {
            String text = chunks.get(i);
            dao.insertChunk(id, i, text, model.embed("search_document: " + text));
        }
        dao.markReady(id);
    }

    @Override
    public List<Hit> search(Search search) {
        if (search == null) {
            throw new IllegalArgumentException("Search request is required");
        }
        requireText(search.query(), 2000);
        int limit = search.topK() == null ? 5 : Math.clamp(search.topK(), 1, 10);
        return dao.nearest(model.embed("search_query: " + search.query()), limit);
    }

    private void requireText(String value, int limit) {
        if (value == null || value.isBlank() || value.length() > limit) {
            throw new IllegalArgumentException("Text required within field limit");
        }
    }
}
