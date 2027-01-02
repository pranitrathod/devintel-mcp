package io.devintel.aigateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EvidenceNormalizerTest {

    private final ObjectMapper json = new ObjectMapper();
    private final EvidenceNormalizer normalizer = new EvidenceNormalizer(json);

    @Test
    void handlesMcpTextContent() throws Exception {
        String evidence = """
                [{"documentId":"doc","chunk":0,"title":"Runbook","text":"Check connections","similarity":0.8}]
                """;
        String envelope = json.writeValueAsString(List.of(Map.of("type", "text", "text", evidence)));
        assertEquals(json.readTree(evidence), json.readTree(normalizer.normalize(envelope)));
    }

    @Test
    void preservesEmptySearch() throws Exception {
        assertEquals("[]", normalizer.normalize("[]"));
    }

    @Test
    void rejectsToolError() {
        assertThrows(IllegalArgumentException.class,
                () -> normalizer.normalize("{\"isError\":true,\"content\":[]}"));
    }
}
