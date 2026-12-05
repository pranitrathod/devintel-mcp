package io.devintel.knowledgeservice;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class KnowledgeService {

    private static final int CHUNK_SIZE = 900;
    private static final int CHUNK_OVERLAP = 150;
    private static final double MIN_SIMILARITY = 0.45;

    private final KnowledgeRepository repository;
    private final EmbeddingModel embeddings;

    KnowledgeService(KnowledgeRepository repository, EmbeddingModel embeddings) {
        this.repository = repository;
        this.embeddings = embeddings;
    }

    @Transactional
    public UUID submit(String title, String body) {
        UUID id = UUID.randomUUID();
        repository.insertDocument(id, title, body);
        repository.enqueue(id);
        return id;
    }

    public List<Map<String, Object>> documents() {
        return repository.listDocuments();
    }

    @Transactional
    public void index(UUID id) {
        KnowledgeRepository.PendingDocument document = repository.lockDocument(id);

        // Kafka can redeliver after a crash between database commit and offset commit.
        if (!"PENDING".equals(document.status())) {
            return;
        }

        List<String> chunks = Chunker.split(document.body(), CHUNK_SIZE, CHUNK_OVERLAP);
        for (int ordinal = 0; ordinal < chunks.size(); ordinal++) {
            String chunk = chunks.get(ordinal);
            String vector = EmbeddingVector.encode(embeddings.embed("search_document: " + chunk));
            repository.insertChunk(id, ordinal, chunk, vector);
        }

        repository.markReady(id);
    }

    public List<Hit> search(String query, int topK) {
        String vector = EmbeddingVector.encode(embeddings.embed("search_query: " + query));
        return repository.search(vector, topK, MIN_SIMILARITY);
    }

    public record Hit(UUID documentId, int chunk, String title, String text, double similarity) {}
}
