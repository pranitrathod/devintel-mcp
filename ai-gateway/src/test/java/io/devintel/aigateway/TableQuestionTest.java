package io.devintel.aigateway;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.beans.factory.annotation.Autowired;
import org.junit.jupiter.api.Test;

@SpringBootTest
@ActiveProfiles("demo")
@AutoConfigureMockMvc
class TableQuestionTest {
    @Autowired MockMvc mvc;

    private org.springframework.test.web.servlet.ResultActions ask(String question) throws Exception {
        return mvc.perform(post("/api/ai/tables/ask").contentType("application/json")
            .content("{\"question\":\"" + question + "\"}"));
    }

    @Test void measuredRowsAreBoundedAndProjected() throws Exception {
        mvc.perform(get("/api/ai/code")).andExpect(status().isOk());
        mvc.perform(get("/api/ai/code")).andExpect(status().isOk());
        ask("What are the data in gateway_samples table?")
            .andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store"))
            .andExpect(jsonPath("$.rows[*].operation", hasItem("Code index")))
            .andExpect(jsonPath("$.rows[0].elapsed_us").isNumber())
            .andExpect(jsonPath("$.rows[0].observed_at_utc",endsWith("Z")))
            .andExpect(jsonPath("$.rows[0]",aMapWithSize(4)));
        ask("Show 1 row from gateway_samples").andExpect(jsonPath("$.rows.length()").value(1))
            .andExpect(jsonPath("$.hasMore").value(true));
    }

    @Test void deniesUnknownPrivateAndUnsafeRequests() throws Exception {
        ask("What are the data in xyz table?").andExpect(status().isNotFound());
        ask("Show 5 rows from documents").andExpect(status().isForbidden());
        for (String question : java.util.List.of("show 26 rows from gateway_samples",
                "gateway_samples; drop table documents", "show gateway_samples and chunks",
                "show gateway_samples where status_code=500", "select * from gateway_samples")) {
            ask(question).andExpect(status().isBadRequest());
        }
    }

    @Autowired org.springframework.jdbc.core.JdbcTemplate db;

    @Test void samePromptReflectsNewMeasurementsAndExcludesOldSamples() throws Exception {
        String prompt = "Which service experienced the highest failure rate between 8 AM and 10 AM on 2026-01-10?";
        long start = java.time.Instant.parse("2026-01-10T02:30:00Z").toEpochMilli();
        try {
            ask(prompt).andExpect(status().isOk()).andExpect(jsonPath("$.rows").isEmpty());
            String insert = "INSERT INTO gateway_samples VALUES (?, ?, 'Test route', ?, ?)";
            db.update(insert, -1, start, 200, 1000);
            db.update(insert, -2, start + 7200000, 503, 9000);
            ask(prompt).andExpect(jsonPath("$.rows[0].requests").value(1))
                .andExpect(jsonPath("$.rows[0].failure_pct").value(0.0));
            db.update(insert, -3, start + 1000, 502, 3000);
            ask(prompt).andExpect(jsonPath("$.rows[0].requests").value(2))
                .andExpect(jsonPath("$.rows[0].failure_pct").value(50.0))
                .andExpect(jsonPath("$.rows[0].avg_ms").value(2.0));
            ask("Show traffic by route between 8 AM and 10 AM on 2026-01-10")
                .andExpect(jsonPath("$.rows[0].operation").value("Test route"));
            ask("How many rows are there in gateway_samples table?")
                .andExpect(jsonPath("$.rows[0].row_count", greaterThanOrEqualTo(3)));
        } finally {
            db.update("DELETE FROM gateway_samples WHERE slot < 0");
        }
    }

    @Test void unsupportedScopesNeverFallBackToAllTraffic() throws Exception {
        ask("Show latency for billing").andExpect(status().isBadRequest());
        ask("Show traffic in the last 48 days").andExpect(status().isBadRequest());
        ask("Show traffic between 25:00 and 26:00").andExpect(status().isBadRequest());
        ask("Show traffic in the last 15 minutes").andExpect(status().isOk());
        ask("Show chunks per document").andExpect(status().isForbidden());
        ask("List connected tables").andExpect(jsonPath("$.rows.length()").value(1));
    }
}
