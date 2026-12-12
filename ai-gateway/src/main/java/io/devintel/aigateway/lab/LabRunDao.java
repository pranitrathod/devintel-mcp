package io.devintel.aigateway.lab;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class LabRunDao {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public LabRunDao(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public Optional<LabRun> find(UUID id) {
        return jdbc.query("SELECT result_json FROM lab_runs WHERE id=?", (rs, n) -> {
            try {
                return json.readValue(rs.getString(1), LabRun.class);
            } catch (JsonProcessingException error) {
                throw new IllegalStateException("Cannot read lab run", error);
            }
        }, id).stream().findFirst();
    }

    @Transactional
    public void save(LabRun run) {
        try {
            jdbc.update("INSERT INTO lab_runs VALUES (?, ?, ?)", run.id(), System.currentTimeMillis(),
                json.writeValueAsString(run));
        } catch (JsonProcessingException error) {
            throw new IllegalStateException("Cannot store lab run", error);
        }
        jdbc.batchUpdate("INSERT INTO lab_samples VALUES (?, ?, ?, ?, ?)", run.measurements(), 100,
            (statement, measurement) -> {
                var hop = measurement.hop();
                statement.setObject(1, run.id());
                statement.setString(2, hop.service());
                statement.setLong(3, hop.observedAt().toEpochMilli());
                statement.setInt(4, hop.statusCode());
                statement.setLong(5, hop.elapsedUs());
            });
        jdbc.update("DELETE FROM lab_runs WHERE id NOT IN (SELECT id FROM lab_runs ORDER BY recorded_at DESC LIMIT 30)");
    }
}
