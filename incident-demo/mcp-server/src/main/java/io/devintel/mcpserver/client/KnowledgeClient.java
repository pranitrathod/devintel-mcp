package io.devintel.mcpserver.client;

import io.devintel.mcpserver.dto.KnowledgeDocumentSummary;
import io.devintel.mcpserver.dto.KnowledgeSearchHit;
import io.devintel.mcpserver.dto.KnowledgeSearchRequest;
import io.devintel.mcpserver.exception.KnowledgeServiceUnavailableException;
import java.util.List;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** REST boundary: MCP never accesses PostgreSQL directly. */
@Component
public class KnowledgeClient {
    private final RestClient restClient;

    public KnowledgeClient(@Qualifier("knowledgeRestClient") RestClient restClient) {
        this.restClient = restClient;
    }

    public List<KnowledgeSearchHit> search(KnowledgeSearchRequest request) {
        try {
            List<KnowledgeSearchHit> hits = restClient.post()
                .uri("/api/knowledge/search")
                .body(request)
                .retrieve()
                .body(new ParameterizedTypeReference<List<KnowledgeSearchHit>>() {});
            return requireBody(hits);
        } catch (RestClientException exception) {
            throw new KnowledgeServiceUnavailableException(exception);
        }
    }

    public List<KnowledgeDocumentSummary> listDocuments() {
        try {
            List<KnowledgeDocumentSummary> documents = restClient.get()
                .uri("/api/knowledge/documents")
                .retrieve()
                .body(new ParameterizedTypeReference<List<KnowledgeDocumentSummary>>() {});
            return requireBody(documents);
        } catch (RestClientException exception) {
            throw new KnowledgeServiceUnavailableException(exception);
        }
    }

    private <T> List<T> requireBody(List<T> body) {
        if (body == null) {
            throw new KnowledgeServiceUnavailableException(
                new IllegalStateException("Knowledge API returned no body"));
        }
        return body;
    }
}
