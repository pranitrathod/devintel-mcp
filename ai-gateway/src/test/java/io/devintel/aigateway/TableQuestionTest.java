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
}
