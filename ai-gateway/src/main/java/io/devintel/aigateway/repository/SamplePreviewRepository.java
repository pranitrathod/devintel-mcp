package io.devintel.aigateway.repository;

import java.time.Instant;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class SamplePreviewRepository {
    private final JdbcTemplate db;

    public SamplePreviewRepository(JdbcTemplate db) {
        this.db = db;
    }

    public long count() {
        return db.queryForObject("SELECT count(*) FROM gateway_samples", Long.class);
    }

    public List<Map<String,Object>> latest(int limit) {
        return db.query("""
            SELECT observed_ms, operation, status_code, elapsed_us
            FROM gateway_samples ORDER BY observed_ms DESC, slot DESC LIMIT ?
            """, (rs, i) -> {
                Map<String,Object> row = new LinkedHashMap<>();
                row.put("observed_at_utc", Instant.ofEpochMilli(rs.getLong(1)).toString());
                row.put("operation", rs.getString(2));
                row.put("status_code", rs.getInt(3));
                row.put("elapsed_us", rs.getLong(4));
                return row;
            }, limit);
    }
}
