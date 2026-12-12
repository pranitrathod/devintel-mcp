package io.devintel.aigateway.analytics;

import com.zaxxer.hikari.HikariDataSource;
import jakarta.annotation.PreDestroy;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Only operator-approved reporting views. No connection settings come from HTTP. */
@Component
public class ReportingConnector {
    private final HikariDataSource pool = new HikariDataSource();
    private final Set<String> views = new TreeSet<>();
    private final JdbcTemplate jdbc;

    public ReportingConnector(@Value("${REPORTS_URL:}") String url,
            @Value("${REPORTS_USER:}") String user, @Value("${REPORTS_PASSWORD:}") String password,
            @Value("${REPORTS_VIEWS:}") String allowed, @Value("${devintel.demo:false}") boolean demo) {
        jdbc = new JdbcTemplate(pool);
        jdbc.setQueryTimeout(4);
        if (demo || allowed.isBlank()) return;
        if (!url.startsWith("jdbc:postgresql://") || user.isBlank() || password.isBlank())
            throw new IllegalArgumentException("Reporting requires a PostgreSQL URL and reader credentials");
        for (String raw : allowed.split(",")) {
            String name = raw.strip();
            if (!name.matches("[a-z][a-z0-9_]{0,62}")) throw new IllegalArgumentException("Invalid view name");
            views.add(name);
        }
        pool.setJdbcUrl(url);
        pool.setUsername(user);
        pool.setPassword(password);
        pool.setReadOnly(true);
        pool.setMinimumIdle(0);
        pool.setMaximumPoolSize(3);
        pool.setConnectionTimeout(3000);
        pool.addDataSourceProperty("socketTimeout", "6");
        pool.addDataSourceProperty("connectTimeout", "3");
    }

    public Set<String> names() {
        return Collections.unmodifiableSet(views);
    }

    public String relation(String name) {
        if (!views.contains(name)) throw new IllegalArgumentException("Unapproved view");
        return "devintel_reports.\"" + name + "\"";
    }

    public List<String> columns(String name) {
        relation(name);
        var columns = jdbc.queryForList("""
            SELECT c.column_name FROM information_schema.columns c
            JOIN information_schema.views v USING (table_schema, table_name)
            WHERE c.table_schema='devintel_reports' AND c.table_name=?
            ORDER BY c.ordinal_position
            """, String.class, name);
        if (columns.isEmpty() || columns.size() > 24 ||
                columns.stream().anyMatch(c -> !c.matches("[a-z][a-z0-9_]{0,62}")))
            throw new IllegalArgumentException("Invalid reporting view schema");
        return columns;
    }

    public List<Map<String,Object>> read(String name, boolean count, int limit) {
        var fields = columns(name);
        String projection = count ? "count(*) AS row_count" : String.join(", ", fields.stream()
            .map(c -> "left(cast(\"" + c + "\" as text), 256) AS \"" + c + "\"").toList());
        return jdbc.queryForList("SELECT " + projection + " FROM " + relation(name) + " LIMIT ?", limit);
    }

    JdbcTemplate jdbc() { return jdbc; }

    @PreDestroy
    void close() { pool.close(); }
}
