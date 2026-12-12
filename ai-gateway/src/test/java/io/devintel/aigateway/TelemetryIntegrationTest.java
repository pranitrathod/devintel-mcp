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
class TelemetryIntegrationTest {
    @Autowired MockMvc mvc;

    @Test void requestCrossesFilterServiceAndRealDatabase() throws Exception {
        mvc.perform(get("/api/ai/code")).andExpect(status().isOk());
        mvc.perform(get("/api/ai/telemetry/live?minutes=5")).andExpect(status().isOk())
           .andExpect(jsonPath("$.requests",greaterThan(0)))
           .andExpect(jsonPath("$.routes[?(@.operation=='Code index')]").isNotEmpty())
           .andExpect(jsonPath("$.buckets.length()").value(12));
        mvc.perform(get("/api/ai/telemetry/live?minutes=-1")).andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.status").value(400));
    }

    @Test void statelessAnalysisDoesNotStoreMessages() throws Exception {
        String path="/api/ai/incidents/investigate";
        mvc.perform(post(path).contentType("application/json").content("""
            {"events":[{"time":"2026-01-01T02:00:00Z","kind":"LOG","service":"demo-test","message":"deadlock detected sample-12345"}]}
            """)).andExpect(status().isOk())
            .andExpect(jsonPath("$.hypotheses[0].cause").value("Database lock contention"));
        mvc.perform(get("/api/ai/telemetry/live")).andExpect(content().string(not(containsString("sample-12345"))));
        mvc.perform(post(path).contentType("application/json").content("{")).andExpect(status().isBadRequest());
        mvc.perform(post(path).contentType("application/json").content("a".repeat(32769))).andExpect(status().is(413));
    }
}
