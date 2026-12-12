package io.devintel.aigateway.analytics;

import io.devintel.aigateway.dto.TableAnswer;
import java.time.*;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class TrafficAnalytics {
    private static final Pattern METRIC = Pattern.compile(
        "\\b(failure rates?|error rates?|failures?|errors?|5xx|latency|slowest|traffic|requests?|response time)\\b");
    private static final Pattern TERMS = Pattern.compile(
        "a|an|one|lab|in|the|of|to|for|and|on|by|with|over|during|per|each|me|please|all|gateway|gateway_samples|ai-gateway|service_events"
        + "|which|what|how|many|rank|show|compare|experienced|had|has|is|was|were|are|received|did|we|have|see|there"
        + "|highest|most|average|avg|slowest|total|count|last|past|between|from|today|yesterday|am|pm|hours?|days?|minutes?"
        + "|routes?|operations?|endpoints?|services?|failures?|rates?|errors?|5xx|latency|traffic|requests?|response|time");
    private final JdbcTemplate gateway;
    private final ReportingConnector reports;
    private final Clock clock;
    private final boolean labEnabled;

    public TrafficAnalytics(JdbcTemplate gateway, ReportingConnector reports,
            @Value("${ANALYTICS_ZONE:Asia/Kolkata}") String zone,
            @Value("${devintel.lab.enabled:false}") boolean labEnabled) {
        this.labEnabled = labEnabled;
        this.gateway = gateway;
        this.reports = reports;
        this.clock = Clock.system(ZoneId.of(zone));
    }

    public static boolean matches(String question) {
        return METRIC.matcher(question).find() &&
            question.matches(".*\\b(which|rank|how many|show|compare|highest|average|slowest|last|past|between|today|yesterday|total)\\b.*");
    }

    public TableAnswer query(String question, boolean analyst) {
        // Reject unrecognized constraints rather than silently reporting a wider population.
        String normalized = question.replaceAll("\\b\\d{4}-\\d{2}-\\d{2}\\b", " ")
            .replaceAll("\\b\\d{1,4}(:\\d{2})?(am|pm)?\\b", " ");
        for (String word : normalized.split("\\s+")) {
            if (!word.isBlank() && !TERMS.matcher(word).matches()) throw new IllegalArgumentException();
        }
        TimeWindow window = TimeWindow.parse(question, clock);
        boolean routes = question.matches(".*\\b(routes?|operations?|endpoints?)\\b.*");
        boolean lab = question.contains("lab");
        if (lab && !labEnabled) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        if (lab && !analyst) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        if (lab && (routes || question.contains("gateway"))) throw new IllegalArgumentException();
        boolean external = !lab && !routes && !question.contains("gateway") && reports.names().contains("service_events");
        if (question.contains("service_events") && !external)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        if (external && !analyst) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        if (external && !reports.columns("service_events").containsAll(List.of("service","observed_at","elapsed_us","status_code")))
            throw new IllegalArgumentException("Missing event columns");

        String dimension = (external || lab) ? "service" : routes ? "operation" : "'ai-gateway'";
        String relation = lab ? "lab_samples" : external ? reports.relation("service_events") : "gateway_samples";
        String timestamp = external ? "observed_at" : "observed_ms";
        String order = question.matches(".*(slowest|latency|response time).*") ? "avg_ms"
            : question.contains("rate") ? "failure_pct"
            : question.matches(".*(fail|error|5xx).*") ? "failures" : "requests";
        String sql = """
            SELECT %s AS target, count(*) AS requests,
                   sum(case when status_code between 500 and 599 then 1 else 0 end) AS failures,
                   100.0 * sum(case when status_code between 500 and 599 then 1 else 0 end) / count(*) AS failure_pct,
                   avg(elapsed_us) / 1000.0 AS avg_ms
            FROM %s WHERE %s >= ? AND %s < ?
            GROUP BY %s ORDER BY %s DESC, target LIMIT 26
            """.formatted(dimension, relation, timestamp, timestamp, dimension, order);
        var jdbc = external ? reports.jdbc() : gateway;
        var rows = jdbc.query(sql, (rs, i) -> {
            Map<String,Object> row = new LinkedHashMap<>();
            row.put(routes ? "operation" : "service", rs.getString(1));
            row.put("requests", rs.getLong(2));
            row.put("failures", rs.getLong(3));
            row.put("failure_pct", rs.getBigDecimal(4).setScale(2, java.math.RoundingMode.HALF_UP));
            row.put("avg_ms", rs.getBigDecimal(5).setScale(2, java.math.RoundingMode.HALF_UP));
            return row;
        }, external ? window.start().atOffset(ZoneOffset.UTC) : window.start().toEpochMilli(),
            external ? window.end().atOffset(ZoneOffset.UTC) : window.end().toEpochMilli());
        String scope = lab ? "Measured synthetic load · latest 30 runs" : external ? "Connected services" : "Gateway only · latest 5,000 retained samples";
        String summary = rows.isEmpty() ? "No measurements in this window."
            : "Ranked by " + order + " descending. Failures are HTTP 5xx.";
        return new TableAnswer(lab ? "lab_samples" : external ? "service_events" : "gateway_samples",
            lab ? "Traffic lab · H2" : external ? "Reporting · PostgreSQL" : "Gateway · H2", clock.instant(),
            rows.stream().limit(25).toList(), rows.size()>25, scope + " · " + window.label() + ". " + summary);
    }
}
