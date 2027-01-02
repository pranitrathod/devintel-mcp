package io.devintel.lab;

import io.micrometer.tracing.Tracer;
import java.time.Instant;
import java.util.*;
import org.springframework.http.ResponseEntity;

/** A diagnostic envelope returned only on the internal lab network. */
public record Lookup(int units, List<Hop> hops) {
    public record Hop(String service, String traceId, String spanId, Instant observedAt,
                      int statusCode, long elapsedUs, String signal) {}

    ResponseEntity<Lookup> finish(Tracer tracer, String service, long start, int status, String signal) {
        var context = Objects.requireNonNull(tracer.currentSpan()).context();
        var result = new ArrayList<>(hops);
        result.add(new Hop(service, context.traceId(), context.spanId(), Instant.now(), status,
            (System.nanoTime() - start) / 1000, signal));
        return ResponseEntity.status(status).body(new Lookup(units, result));
    }
}
