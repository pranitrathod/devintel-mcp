package io.devintel.mcpserver;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** Small immutable public corpus. TF-IDF is a sparse-vector baseline, not neural embeddings. */
@Service
@Profile("portfolio")
public class PortfolioKnowledge {

    private static final Pattern WORD = Pattern.compile("[a-z0-9]+");
    private static final Set<String> STOP = Set.of(
            "a", "an", "the", "is", "are", "to", "of", "for", "in", "and", "or",
            "how", "what", "why", "with", "my", "i", "it", "on", "do", "can");

    private static final List<Runbook> RUNBOOKS = List.of(
            new Runbook("RB-001", "HikariCP connection pool exhaustion", "Database",
                    "Symptoms: HikariPool connection request timed out; all connections active; HTTP 503 errors. Inspect active and pending connections, long transactions, slow SQL, connection leaks and database CPU. Close leaked resources, shorten transactions, tune SQL and verify recovery with connection metrics. Do not blindly increase pool size."),
            new Runbook("RB-002", "Kafka consumer lag", "Messaging",
                    "Symptoms: consumer group lag rises while producers continue. Compare incoming throughput, consumer processing rate and partition skew. Check rebalances, poll timeouts, slow downstream dependencies and error retries. Scale consumers up to partition count and verify committed offsets and lag trend."),
            new Runbook("RB-003", "Duplicate event processing", "Distributed systems",
                    "Kafka at-least-once delivery can redeliver after a crash before offset commit. Use an idempotency key and a database unique constraint. Record the business change and processed event in one transaction. A transactional outbox protects database-to-broker publication; duplicate publication remains possible."),
            new Runbook("RB-004", "Spring Boot startup failure", "Java",
                    "Check startup logs for BeanCreationException, port already in use, missing configuration or database connectivity. Verify environment variables, dependency versions and readiness probes. Inspect the root exception rather than restarting repeatedly. Confirm actuator health after the fix."),
            new Runbook("RB-005", "RAG retrieval quality", "AI engineering",
                    "Poor retrieval can arise from chunk size, missing source metadata, mismatched query embeddings or an overly strict similarity threshold. Use the same embedding model for documents and queries. Evaluate recall at k with labeled questions, track citations and test abstention when no relevant evidence exists."),
            new Runbook("RB-006", "MCP connection troubleshooting", "AI engineering",
                    "Verify the Streamable HTTP endpoint, JSON-RPC initialize response, protocol version, transport configuration and authorization. Discover tools with tools/list and invoke the advertised schema via tools/call. Handle timeouts, session headers when stateful and explicit tool errors."),
            new Runbook("RB-007", "Redis cache inconsistency", "Caching",
                    "For stale reads after updates, inspect cache-aside invalidation, TTL and concurrent requests. Update the source of truth before invalidating the cache. Use bounded TTL and consider versioned keys for race conditions. Monitor hit ratio and downstream load."),
            new Runbook("RB-008", "HTTP 503 and service readiness", "Reliability",
                    "HTTP 503 often indicates an unavailable upstream service or an overloaded application. Check health probes, deployment events, connection limits, circuit breaker state and request latency. Separate liveness from readiness, route traffic only to ready instances and use bounded retries with backoff."));

    private final Map<String, Double> inverseDocumentFrequency = buildIdf();
    private final List<IndexedRunbook> index = RUNBOOKS.stream()
            .map(book -> new IndexedRunbook(book, vector(book.title() + " " + book.body())))
            .toList();

    public List<Runbook> documents() {
        return RUNBOOKS;
    }

    public List<SearchHit> search(String query) {
        if (query == null || query.isBlank() || query.length() > 1_000) {
            throw new IllegalArgumentException("Enter a query of 1 to 1000 characters.");
        }
        Map<String, Double> queryVector = vector(query);
        return index.stream()
                .map(item -> new SearchHit(item.book().id(), 0, item.book().title(),
                        item.book().category(), item.book().body(),
                        cosine(queryVector, item.weights())))
                .filter(hit -> hit.similarity() > 0.04)
                .sorted(Comparator.comparingDouble(SearchHit::similarity).reversed())
                .limit(3)
                .toList();
    }

    private Map<String, Double> buildIdf() {
        Map<String, Integer> frequency = new HashMap<>();
        for (Runbook book : RUNBOOKS) {
            for (String token : counts(book.title() + " " + book.body()).keySet()) {
                frequency.merge(token, 1, Integer::sum);
            }
        }
        Map<String, Double> weights = new HashMap<>();
        frequency.forEach((token, count) ->
                weights.put(token, Math.log((RUNBOOKS.size() + 1.0) / (count + 1)) + 1));
        return Map.copyOf(weights);
    }

    private Map<String, Double> vector(String text) {
        Map<String, Double> result = new HashMap<>();
        counts(text).forEach((token, count) -> {
            Double idf = inverseDocumentFrequency.get(token);
            if (idf != null) result.put(token, (1 + Math.log(count)) * idf);
        });
        return Map.copyOf(result);
    }

    private static Map<String, Integer> counts(String text) {
        Map<String, Integer> counts = new HashMap<>();
        var matcher = WORD.matcher(text.toLowerCase(Locale.ROOT));
        while (matcher.find()) {
            String word = matcher.group();
            if (!STOP.contains(word)) counts.merge(word, 1, Integer::sum);
        }
        return counts;
    }

    private static double cosine(Map<String, Double> first, Map<String, Double> second) {
        double firstNorm = first.values().stream().mapToDouble(v -> v * v).sum();
        double secondNorm = second.values().stream().mapToDouble(v -> v * v).sum();
        if (firstNorm == 0 || secondNorm == 0) return 0;
        double dot = first.entrySet().stream()
                .mapToDouble(entry -> entry.getValue() * second.getOrDefault(entry.getKey(), 0.0))
                .sum();
        return Math.min(1, dot / Math.sqrt(firstNorm * secondNorm));
    }

    public record Runbook(String id, String title, String category, String body) {}
    public record SearchHit(String documentId, int chunk, String title,
                            String category, String text, double similarity) {}
    private record IndexedRunbook(Runbook book, Map<String, Double> weights) {}
}
