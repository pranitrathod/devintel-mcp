package io.devintel.mcpserver;

import io.devintel.mcpserver.client.KnowledgeClient;
import io.devintel.mcpserver.dto.KnowledgeSearchRequest;
import io.devintel.mcpserver.exception.KnowledgeServiceUnavailableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class KnowledgeClientTest {
    private MockRestServiceServer server;
    private KnowledgeClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://knowledge-service");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new KnowledgeClient(builder.build());
    }

    @Test
    void sendsTypedSearchRequestAndDecodesEvidence() {
        server.expect(requestTo("http://knowledge-service/api/knowledge/search"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(content().json("{\"query\":\"pool\",\"topK\":5}"))
            .andRespond(withSuccess("""
                [{"documentId":"123e4567-e89b-12d3-a456-426614174000",
                  "chunk":2,"title":"Pool","text":"Inspect connections","similarity":0.9}]
                """, MediaType.APPLICATION_JSON));

        var hit = client.search(new KnowledgeSearchRequest("pool", 5)).getFirst();
        assertEquals(2, hit.chunk());
        assertEquals("Inspect connections", hit.text());
        server.verify();
    }

    @Test
    void preservesDocumentListJsonContract() {
        server.expect(requestTo("http://knowledge-service/api/knowledge/documents"))
            .andExpect(method(HttpMethod.GET))
            .andRespond(withSuccess("""
                [{"id":"123e4567-e89b-12d3-a456-426614174000","title":"Pool",
                  "status":"READY","created_at":"2026-12-12T00:00:00Z"}]
                """, MediaType.APPLICATION_JSON));
        var document = client.listDocuments().getFirst();
        assertEquals("READY", document.status());
        assertEquals("2026-12-12T00:00:00Z", document.createdAt());
        server.verify();
    }

    @Test
    void translatesUpstreamFailuresWithoutLeakingResponseBody() {
        server.expect(requestTo("http://knowledge-service/api/knowledge/documents"))
            .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE).body("internal error detail"));

        var error = assertThrows(KnowledgeServiceUnavailableException.class, client::listDocuments);
        assertEquals("Knowledge service is temporarily unavailable", error.getMessage());
        server.verify();
    }
}
