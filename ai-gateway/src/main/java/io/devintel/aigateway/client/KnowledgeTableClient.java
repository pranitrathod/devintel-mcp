package io.devintel.aigateway.client;

import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class KnowledgeTableClient {
    private final RestClient client;

    public KnowledgeTableClient(@Value("${KNOWLEDGE_URL:http://localhost:8081}") String url) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(1500);
        factory.setReadTimeout(5000);
        client = RestClient.builder().baseUrl(url).requestFactory(factory).build();
    }

    public List<Map<String,Object>> preview(String table, int limit, String authorization) {
        return client.get().uri("/api/knowledge/tables/{table}?limit={limit}", table, limit)
            .header(HttpHeaders.AUTHORIZATION, authorization)
            .retrieve().body(new ParameterizedTypeReference<>() {});
    }
}
