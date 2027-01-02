package io.devintel.aigateway.service;

import io.devintel.aigateway.analytics.*;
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
    private static final Map<String,String> COUNTS = Map.of(
        "documents","document_count", "chunks","chunk_count", "ingestion_outbox","outbox_count",
        "ingestion_dead_letters","dead_letter_count");
    private final ReportingConnector reports;
    private final TrafficAnalytics traffic;
    private final SamplePreviewRepository samples;
    private final KnowledgeTableClient knowledge;
    private final AccessPolicy access;

    public TableQuestionService(SamplePreviewRepository samples, KnowledgeTableClient knowledge, AccessPolicy access,
            ReportingConnector reports, TrafficAnalytics traffic) {
        this.traffic = traffic;
        this.reports = reports;
        this.samples = samples;
        this.knowledge = knowledge;
        this.access = access;
    }

    public boolean matches(String text) {
        String q = text.strip().toLowerCase(Locale.ROOT);
        if (q.contains("/api/") || q.matches("^(trace|explain|which tables? does|what does|where is) .*")) return false;
        return TrafficAnalytics.matches(q) || q.contains("connected tables") ||
            (q.contains("table") || !tables(q).isEmpty() || q.contains("per document"))
            && q.matches(".*\\b(show|list|display|preview|fetch|read|give me|what.s in|what is in|data|rows?|records?|contents?|entries|values|count|how many|columns|status|per document)\\b.*");
    }

    private Set<String> tables(String question) {
        Set<String> names = new LinkedHashSet<>();
        for (String word : question.split("[^a-z0-9_]+")) {
            if ("gateway_samples".equals(word) || KNOWLEDGE.contains(word) || reports.names().contains(word)) names.add(word);
        }
        return names;
    }

    private TableAnswer aggregate(String name, String source, List<Map<String,Object>> rows) {
        if (rows == null) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
        return new TableAnswer(name, source, Instant.now(), rows.stream().limit(25).toList(), rows.size() > 25,
            rows.isEmpty() ? "No matching records." : "Computed from the connected database.");
    }

    public TableAnswer answer(String question, String authorization) {
        String text = question.toLowerCase(Locale.ROOT).strip().replaceAll("[?!.]+$", "");
        boolean analyst = !access.isDemo() && access.authorized(authorization);
        if (text.matches(".*(?:[;=<>]|--|\\b(?:drop|insert|alter|update|delete|select|union|truncate|join|password|token|payload)\\b).*"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        if (text.matches("(show|list|what are) (the )?connected tables")) {
            List<Map<String,Object>> catalog = new ArrayList<>();
            catalog.add(Map.of("table","gateway_samples","source","Gateway"));
            if (analyst) {
                KNOWLEDGE.stream().sorted().forEach(n -> catalog.add(Map.of("table",n,"source","Knowledge")));
                reports.names().forEach(n -> catalog.add(Map.of("table",n,"source","Reporting")));
            }
            return aggregate("Available tables", "Authorized catalog", catalog);
        }
        if (TrafficAnalytics.matches(text)) return traffic.query(text, analyst);
        String report = null;
        if (text.matches("(show |list |count |how many )?(the )?(number of )?chunks (per|for each|by) document"))
            report = "document_chunks";
        if (text.matches("(show |list |count |how many )?documents (grouped )?by status"))
            report = "document_status";
        if (report != null) {
            if (!analyst) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
            return aggregate(report, "Knowledge · PostgreSQL", knowledge.preview(report, 26, authorization));
        }
        Set<String> names = tables(text);
        if (names.size() > 1) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        if (names.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        String name = names.iterator().next();
        boolean local = "gateway_samples".equals(name);
        if (!local && !analyst) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        boolean external = !local && !KNOWLEDGE.contains(name);
        if (external && text.matches("(show |list |what are )?(the )?columns (in |of |for )?(table )?" + name + "( table)?"))
            return aggregate(name, "Reporting · PostgreSQL", reports.columns(name).stream()
                .map(c -> Map.<String,Object>of("column",c)).toList());
        if (text.matches("(count|how many|show count of)( (rows|records|entries))?( are there)?( in| from| of)?( the)?( table)? " + name + "( table)?")) {
            if (local) return aggregate(name,"Gateway · H2", List.of(Map.of("row_count",samples.count())));
            if (external) return aggregate(name,"Reporting · PostgreSQL",reports.read(name,true,1));
            return aggregate(name,"Knowledge · PostgreSQL",knowledge.preview(COUNTS.get(name),1,authorization));
        }
        if (UNSUPPORTED.matcher(text).find()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        String words = text.replace(name, " ").replaceAll("[?.!`]", " ");
        words = SIZE.matcher(words).replaceAll(" ");
        for (String word : words.split("\\s+")) {
            if (!word.isEmpty() && !word.matches("what|what.s|is|are|there|in|on|of|from|the|a|me|can|you|please|show|display|give|list|preview|fetch|read|see|get|data|table|rows?|records?|entries|contents?|values|latest|recent|last|all|stored|available|public"))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        var size = SIZE.matcher(text);
        int limit = size.find() ? Integer.parseInt(size.group(1)) : 10;
        if (limit < 1 || limit > 25) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        List<Map<String,Object>> result = local ? samples.latest(limit + 1)
            : external ? reports.read(name, false, limit + 1) : knowledge.preview(name, limit + 1, authorization);
        if (result == null) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
        var rows = result.stream().limit(limit).toList();
        String message = rows.isEmpty() ? "No rows found in " + name + "."
            : "Showing " + rows.size() + " rows from " + name + ".";
        return new TableAnswer(name, local ? "Gateway · H2" : external ? "Reporting · PostgreSQL" : "Knowledge · PostgreSQL", Instant.now(),
            rows, result.size() > limit, message);
    }
}
