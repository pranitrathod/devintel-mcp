package io.devintel.aigateway.telemetry.dao;

import io.devintel.aigateway.telemetry.model.RequestSample;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcTelemetryDao implements TelemetryDao {
    private static final int CAPACITY = 5000;
    private final JdbcTemplate jdbc;
    private final AtomicInteger next = new AtomicInteger();

    public JdbcTelemetryDao(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void append(RequestSample sample) {
        int slot = next.getAndUpdate(i -> (i + 1) % CAPACITY);
        jdbc.update("""
            MERGE INTO gateway_samples (slot, observed_ms, operation, status_code, elapsed_us)
            KEY(slot) VALUES (?, ?, ?, ?, ?)
            """, slot, sample.observedMs(), sample.operation(), sample.status(), sample.elapsedUs());
    }

    @Override
    public List<RequestSample> since(long cutoffMs) {
        return jdbc.query("""
            SELECT observed_ms, operation, status_code, elapsed_us
            FROM gateway_samples WHERE observed_ms >= ? ORDER BY observed_ms
            """, (rs, n) -> new RequestSample(rs.getLong(1), rs.getString(2), rs.getInt(3), rs.getLong(4)), cutoffMs);
    }
}
