package io.devintel.aigateway;

import io.devintel.aigateway.controller.CaseController;
import io.devintel.aigateway.controller.IncidentController;
import io.devintel.aigateway.analysis.IncidentAnalyzer;
import io.devintel.aigateway.config.AccessPolicy;
import io.devintel.aigateway.exception.ApiExceptionHandler;
import io.devintel.aigateway.service.CaseService;


import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ApiErrorContractTest {
    private final CaseService service = mock(CaseService.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new CaseController(service),
                new IncidentController(new IncidentAnalyzer()))
            .setControllerAdvice(new ApiExceptionHandler()).build();
    }

    @Test
    void rejectsMissingIdempotencyKeyAndInvalidBatch() throws Exception {
        mvc.perform(post("/api/ai/cases").contentType(MediaType.APPLICATION_JSON).content("{\"events\":[]}"))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").exists());
        mvc.perform(post("/api/ai/cases").header("Idempotency-Key", UUID.randomUUID())
                .contentType(MediaType.APPLICATION_JSON).content("{\"events\":[]}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
            .andExpect(jsonPath("$.fieldErrors.events").exists());
        verifyNoInteractions(service);
    }

    @Test
    void rejectsInvalidNestedEvent() throws Exception {
        mvc.perform(post("/api/ai/incidents/investigate").contentType(MediaType.APPLICATION_JSON)
                .content("{\"events\":[{\"service\":\"\",\"message\":\"bad\"}]}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void mapsStatusExceptionsAndInternalFailures() throws Exception {
        when(service.report("missing")).thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND));
        mvc.perform(post("/api/ai/cases/missing/rca"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("NOT_FOUND"))
            .andExpect(header().exists("X-Request-Id"));

        when(service.list()).thenThrow(new IllegalStateException("private token"));
        mvc.perform(get("/api/ai/cases"))
            .andExpect(status().isInternalServerError())
            .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
            .andExpect(content().string(not(containsString("private token"))));
    }

    @Test
    void authorizationFilterUsesStructuredError() throws Exception {
        MockMvc secured = MockMvcBuilders.standaloneSetup(new CaseController(service))
            .setControllerAdvice(new ApiExceptionHandler())
            .addFilters(new AccessPolicy("", true)).build();
        secured.perform(post("/api/ai/cases"))
            .andExpect(status().isForbidden())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.code").value("FORBIDDEN"))
            .andExpect(header().exists("X-Request-Id"));
    }
}
