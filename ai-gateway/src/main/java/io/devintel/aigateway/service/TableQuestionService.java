package io.devintel.aigateway.service;

import io.devintel.aigateway.client.KnowledgeTableClient;
import io.devintel.aigateway.config.AccessPolicy;
import io.devintel.aigateway.dto.TableAnswer;
import io.devintel.aigateway.repository.SamplePreviewRepository;
import java.time.Instant;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/** A narrow, read-only tool. Never execute SQL supplied by a person or a model. */
@Service
public class TableQuestionService {
    private static final Set<String> KNOWLEDGE = Set.of("documents", "chunks", "ingestion_outbox", "ingestion_dead_letters");
    private static final Pattern SIZE = Pattern.compile("\\b(?:first|last|latest|top|show|limit|give me) +([0-9]{1,5})\\b");
    private static final Pattern UNSUPPORTED = Pattern.compile(
        "(?i)\\b(?:select|drop|delete|truncate|insert|alter|update|merge|union|where|join|count|group|between|before|after|password|token|payload|body|embedding|filter|only|how many)\\b|[;=<>]|--");
    private final SamplePreviewRepository samples;
    private final KnowledgeTableClient knowledge;
    private final AccessPolicy access;

    public TableQuestionService(SamplePreviewRepository samples, KnowledgeTableClient knowledge, AccessPolicy access) {
        this.samples = samples;
        this.knowledge = knowledge;
        this.access = access;
    }

    public static boolean matches(String text) {
        String q = text.toLowerCase(Locale.ROOT);
        return !q.contains("/api/") && (q.matches("(?s).*\\b(?:data|rows?|records?|contents?|entries|values)\\b.*")
            && (q.contains("table") || !tables(q).isEmpty()) || !tables(q).isEmpty()
            && q.matches("(?s)^(?:show|preview|list|display|fetch|select|give me|what.s in|what is in)\\b.*"));
    }

    private static Set<String> tables(String question) {
        Set<String> names = new LinkedHashSet<>();
        for (String word : question.split("[^a-z0-9_]+")) {
            if ("gateway_samples".equals(word) || KNOWLEDGE.contains(word)) names.add(word);
        }
        return names;
    }

    public TableAnswer answer(String question, String authorization) {
        String text = question.toLowerCase(Locale.ROOT).strip();
        Set<String> names = tables(text);
        if (UNSUPPORTED.matcher(text).find() || names.size() > 1)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        if (names.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        String name = names.iterator().next();
        String words = text.replace(name, " ").replaceAll("[?.!`]", " ");
        words = SIZE.matcher(words).replaceAll(" ");
        for (String word : words.split("\\s+")) {
            if (!word.isEmpty() && !word.matches("what|what.s|is|are|there|in|on|of|from|the|a|me|can|you|please|show|display|give|list|preview|fetch|read|see|get|data|table|rows?|records?|entries|contents?|values|latest|recent|last|all|stored|available|public"))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        var size = SIZE.matcher(text);
        int limit = size.find() ? Integer.parseInt(size.group(1)) : 10;
        if (limit < 1 || limit > 25) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        boolean local = "gateway_samples".equals(name);
        if (!local && (access.isDemo() || !access.authorized(authorization)))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);

        List<Map<String,Object>> result = local ? samples.latest(limit + 1)
            : knowledge.preview(name, limit + 1, authorization);
        if (result == null) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
        var rows = result.stream().limit(limit).toList();
        String message = rows.isEmpty() ? "No rows found in " + name + "."
            : "Showing " + rows.size() + " rows from " + name + ".";
        return new TableAnswer(name, local ? "Gateway · H2" : "Knowledge · PostgreSQL", Instant.now(),
            rows, result.size() > limit, message);
    }
}
