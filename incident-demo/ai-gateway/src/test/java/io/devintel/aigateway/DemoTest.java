package io.devintel.aigateway;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.beans.factory.annotation.Autowired;
import org.junit.jupiter.api.Test;

@SpringBootTest
@ActiveProfiles("demo")
@AutoConfigureMockMvc
class DemoTest {
    @Autowired MockMvc mvc;
    @Test void publicDataAndPrivilegedRoutesAreSeparated() throws Exception {
        mvc.perform(get("/api/ai/cases")).andExpect(status().isOk())
           .andExpect(jsonPath("$.cases[0].incident.synthetic").value(true))
           .andExpect(jsonPath("$.cases[0].sensitivity[?(@.omitted=='orders')].severity").value(org.hamcrest.Matchers.contains("NORMAL")))
           .andExpect(header().string("X-Frame-Options","DENY"));
        mvc.perform(get("/api/ai/code")).andExpect(status().isOk())
           .andExpect(jsonPath("$.units[?(@.name=='CaseController')]").isNotEmpty());
        for(String path:java.util.List.of("/api/ai/lab/runs","/api/ai/chat","/api/ai/cases","/api/ai/code","/api/ai/incidents/investigate"))
            mvc.perform(post(path)).andExpect(status().isForbidden());
        mvc.perform(get("/api/ai/lab/enabled")).andExpect(status().isForbidden());
        mvc.perform(post("/devintel.svg")).andExpect(status().isForbidden());
        mvc.perform(get("/other.svg")).andExpect(status().isForbidden());
        mvc.perform(get("/actuator/info")).andExpect(status().isForbidden());
    }
}
