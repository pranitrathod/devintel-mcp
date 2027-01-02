package io.devintel.lab;

import io.micrometer.tracing.Tracer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Profile({"checkout","orders"})
@Component
class DownstreamLookup {
    private final RestClient client;
    private final Tracer tracer;

    DownstreamLookup(RestClient.Builder builder, Tracer tracer, @Value("${DOWNSTREAM_URL}") String url) {
        var transport = new SimpleClientHttpRequestFactory();
        transport.setConnectTimeout(1000);
        transport.setReadTimeout(3000);
        // Use Boot's instrumented builder to propagate traceparent across JVMs.
        this.client = builder.baseUrl(url).requestFactory(transport).build();
        this.tracer = tracer;
    }

    ResponseEntity<Lookup> call(String service, String path) {
        long start = System.nanoTime();
        return client.get().uri(path).exchange((request, response) -> {
            boolean success = response.getStatusCode().is2xxSuccessful();
            Lookup lookup = response.bodyTo(Lookup.class);
            if (lookup == null) throw new IllegalStateException("Missing downstream measurements");
            return lookup.finish(tracer, service, start, success ? 200 : 502,
                success ? "fulfilled" : "downstream_" + response.getStatusCode().value());
        });
    }
}
