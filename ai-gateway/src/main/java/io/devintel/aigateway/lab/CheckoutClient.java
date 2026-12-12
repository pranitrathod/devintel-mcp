package io.devintel.aigateway.lab;

import io.devintel.aigateway.lab.LabRun.Hop;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
@Profile("!demo")
@ConditionalOnProperty(name="devintel.lab.enabled", havingValue="true")
public class CheckoutClient {
    private record Lookup(int units, List<Hop> hops) {}
    private final RestClient client;

    public CheckoutClient(@Value("${LAB_CHECKOUT_URL}") String url) {
        var transport = new SimpleClientHttpRequestFactory();
        transport.setConnectTimeout(1000);
        transport.setReadTimeout(5000);
        // A new trace starts at checkout for every generated request.
        client = RestClient.builder().baseUrl(url).requestFactory(transport).build();
    }

    public List<Hop> request() {
        return client.get().uri("/checkout").exchange((request, response) -> {
            Lookup lookup = response.bodyTo(Lookup.class);
            if (lookup == null || lookup.hops() == null || !complete(lookup.hops(), response.getStatusCode().value()))
                throw new RestClientException("Incomplete lab trace");
            return lookup.hops();
        });
    }

    private boolean complete(List<Hop> hops, int status) {
        return hops.stream().map(Hop::service).toList().equals(List.of("inventory","orders","checkout"))
            && hops.getLast().statusCode() == status
            && hops.stream().map(Hop::traceId).distinct().count() == 1
            && hops.stream().map(Hop::spanId).distinct().count() == 3
            && hops.stream().allMatch(h -> h.observedAt() != null && h.elapsedUs() >= 0
                && h.traceId().matches("[0-9a-f]{32}") && h.spanId().matches("[0-9a-f]{16}")
                && h.signal().matches("[a-z0-9_]{1,40}"));
    }
}
