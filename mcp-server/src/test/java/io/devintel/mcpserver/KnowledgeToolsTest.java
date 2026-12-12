package io.devintel.mcpserver;

import io.devintel.mcpserver.client.KnowledgeClient;
import io.devintel.mcpserver.dto.KnowledgeSearchHit;
import io.devintel.mcpserver.dto.KnowledgeSearchRequest;
import io.devintel.mcpserver.tool.KnowledgeTools;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class KnowledgeToolsTest {
    private final KnowledgeClient client = mock(KnowledgeClient.class);
    private final KnowledgeTools tools = new KnowledgeTools(client);

    @Test
    void delegatesSearchWithFixedLimitAndPreservesEvidence() {
        var hit = new KnowledgeSearchHit(UUID.randomUUID(), 1, "Pool", "Inspect connections", 0.9);
        var request = new KnowledgeSearchRequest("connection timeout", 5);
        when(client.search(request)).thenReturn(List.of(hit));

        assertEquals(List.of(hit), tools.searchDocuments("connection timeout"));
        verify(client).search(request);
    }

    @Test
    void rejectsInvalidQueryBeforeNetworkCall() {
        assertThrows(IllegalArgumentException.class, () -> tools.searchDocuments(" "));
        assertThrows(IllegalArgumentException.class, () -> tools.searchDocuments(null));
        verifyNoInteractions(client);
    }

    @Test
    void listsDocumentsThroughClient() {
        when(client.listDocuments()).thenReturn(List.of());
        assertEquals(List.of(), tools.listDocuments());
        verify(client).listDocuments();
    }
}
