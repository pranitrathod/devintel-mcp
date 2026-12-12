package io.devintel.knowledgeservice.service.impl;

import io.devintel.knowledgeservice.Chunker;
import io.devintel.knowledgeservice.dao.KnowledgeDao;
import io.devintel.knowledgeservice.dao.KnowledgeDao.LockedDocument;
import io.devintel.knowledgeservice.dto.DocumentReceipt;
import io.devintel.knowledgeservice.dto.DocumentResponse;
import io.devintel.knowledgeservice.dto.SearchHitResponse;
import io.devintel.knowledgeservice.dto.SearchRequest;
import io.devintel.knowledgeservice.dto.UploadDocumentRequest;
import io.devintel.knowledgeservice.exception.EmbeddingUnavailableException;
import io.devintel.knowledgeservice.exception.InvalidKnowledgeRequestException;
import io.devintel.knowledgeservice.service.KnowledgeService;
import java.util.List;
import java.util.UUID;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Accepts runbooks, indexes them asynchronously and searches ready documents. */
@Service
public class KnowledgeServiceImpl implements KnowledgeService {

    private static final int MAX_TITLE_LENGTH = 200;
    private static final int MAX_DOCUMENT_LENGTH = 50_000;
    private static final int MAX_QUERY_LENGTH = 2_000;
    private static final int DEFAULT_SEARCH_LIMIT = 5;
    private static final int MAX_SEARCH_LIMIT = 10;
    private static final int CHUNK_SIZE = 900;
    private static final int CHUNK_OVERLAP = 150;
    private static final String PENDING = "PENDING";

    private final KnowledgeDao knowledgeDao;
    private final EmbeddingModel embeddingModel;

    public KnowledgeServiceImpl(KnowledgeDao knowledgeDao, EmbeddingModel embeddingModel) {
        this.knowledgeDao = knowledgeDao;
        this.embeddingModel = embeddingModel;
    }

    /**
     * Write the document and Kafka outbox event in one database transaction.
     * If either write fails, neither should be committed.
     * The response is PENDING because embedding happens after Kafka delivery.
     */
    @Override
    @Transactional
    public DocumentReceipt submit(UploadDocumentRequest request) {
        validateUpload(request);

        UUID documentId = UUID.randomUUID();
        knowledgeDao.insertDocument(documentId, request.title(), request.text());
        knowledgeDao.enqueue(documentId);

        return new DocumentReceipt(documentId, PENDING);
    }

    @Override
    public List<DocumentResponse> documents() {
        return knowledgeDao.documents();
    }

    /**
     * Called by the Kafka consumer. A database row lock prevents concurrent
     * deliveries from indexing the same document twice. All chunk writes and
     * the READY transition commit together; exceptions roll back the work.
     */
    @Override
    @Transactional
    public void index(UUID documentId) {
        LockedDocument document = knowledgeDao.lock(documentId);
        if (!PENDING.equals(document.status())) {
            return; // Already processed or terminally failed.
        }

        List<String> chunks = Chunker.split(document.body(), CHUNK_SIZE, CHUNK_OVERLAP);
        for (int ordinal = 0; ordinal < chunks.size(); ordinal++) {
            String chunkText = chunks.get(ordinal);
            float[] embedding = embed("search_document: " + chunkText);
            knowledgeDao.insertChunk(documentId, ordinal, chunkText, embedding);
        }
        knowledgeDao.markReady(documentId);
    }

    /** Embed the question and return the closest stored document chunks. */
    @Override
    public List<SearchHitResponse> search(SearchRequest request) {
        int limit = validateSearch(request);
        float[] questionEmbedding = embed("search_query: " + request.query());
        return knowledgeDao.nearest(questionEmbedding, limit);
    }

    private void validateUpload(UploadDocumentRequest request) {
        if (request == null) {
            throw new InvalidKnowledgeRequestException("Upload request is required");
        }
        requireText(request.title(), "title", MAX_TITLE_LENGTH);
        requireText(request.text(), "text", MAX_DOCUMENT_LENGTH);
    }

    private int validateSearch(SearchRequest request) {
        if (request == null) {
            throw new InvalidKnowledgeRequestException("Search request is required");
        }
        requireText(request.query(), "query", MAX_QUERY_LENGTH);
        int limit = request.topK() == null ? DEFAULT_SEARCH_LIMIT : request.topK();
        if (limit < 1 || limit > MAX_SEARCH_LIMIT) {
            throw new InvalidKnowledgeRequestException("topK must be between 1 and 10");
        }
        return limit;
    }

    private float[] embed(String text) {
        try {
            return embeddingModel.embed(text);
        } catch (RuntimeException exception) {
            // Do not swallow model failures: HTTP advice or Kafka recovery handles them.
            throw new EmbeddingUnavailableException(exception);
        }
    }

    private void requireText(String value, String field, int limit) {
        if (value == null || value.isBlank() || value.length() > limit) {
            throw new InvalidKnowledgeRequestException(
                field + " must be nonblank and at most " + limit + " characters");
        }
    }
}
