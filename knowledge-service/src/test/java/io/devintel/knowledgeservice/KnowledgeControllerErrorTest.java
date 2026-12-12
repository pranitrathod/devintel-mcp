package io.devintel.knowledgeservice;

import io.devintel.knowledgeservice.controller.KnowledgeController;
import io.devintel.knowledgeservice.exception.GlobalExceptionHandler;
import io.devintel.knowledgeservice.exception.EmbeddingUnavailableException;
import io.devintel.knowledgeservice.exception.DocumentNotFoundException;
import io.devintel.knowledgeservice.service.KnowledgeService;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.hamcrest.Matchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class KnowledgeControllerErrorTest {
    private final KnowledgeService service = mock(KnowledgeService.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new KnowledgeController(service))
            .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @Test
    void rejectsInvalidFieldsBeforeServiceCall() throws Exception {
        mvc.perform(post("/api/knowledge/documents").contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"\",\"text\":\"\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
            .andExpect(jsonPath("$.fieldErrors.title").exists())
            .andExpect(jsonPath("$.fieldErrors.text").exists())
            .andExpect(header().exists("X-Request-Id"))
            .andExpect(jsonPath("$.requestId").isNotEmpty());
        verifyNoInteractions(service);
    }

    @Test
    void rejectsMalformedJsonAndOutOfRangeSearch() throws Exception {
        mvc.perform(post("/api/knowledge/documents").contentType(MediaType.APPLICATION_JSON).content("{"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("MALFORMED_JSON"));
        mvc.perform(post("/api/knowledge/search").contentType(MediaType.APPLICATION_JSON)
                .content("{\"query\":\"pool\",\"topK\":11}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.fieldErrors.topK").exists());
        verifyNoInteractions(service);
    }

    @Test
    void mapsDatabaseFailureWithoutLeakingDetails() throws Exception {
        when(service.documents()).thenThrow(new DataAccessResourceFailureException("secret jdbc password"));
        mvc.perform(get("/api/knowledge/documents"))
            .andExpect(status().isServiceUnavailable())
            .andExpect(jsonPath("$.code").value("STORAGE_UNAVAILABLE"))
            .andExpect(content().string(not(containsString("secret jdbc password"))));
    }

    @Test
    void mapsConflictAndMissingDocument() throws Exception {
        when(service.submit(any())).thenThrow(new DataIntegrityViolationException("private SQL"));
        mvc.perform(post("/api/knowledge/documents").contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Runbook\",\"text\":\"Evidence\"}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("DATA_CONFLICT"))
            .andExpect(content().string(not(containsString("private SQL"))));

        when(service.documents()).thenThrow(new DocumentNotFoundException(UUID.randomUUID()));
        mvc.perform(get("/api/knowledge/documents"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("DOCUMENT_NOT_FOUND"));
    }

    @Test
    void mapsModelFailureAndUnexpectedErrorSafely() throws Exception {
        when(service.search(any())).thenThrow(new EmbeddingUnavailableException(new IllegalStateException("internal model URL")));
        mvc.perform(post("/api/knowledge/search").contentType(MediaType.APPLICATION_JSON)
                .content("{\"query\":\"pool\",\"topK\":5}"))
            .andExpect(status().isServiceUnavailable())
            .andExpect(jsonPath("$.code").value("EMBEDDING_UNAVAILABLE"))
            .andExpect(content().string(not(containsString("internal model URL"))));

        when(service.documents()).thenThrow(new IllegalStateException("private internal error"));
        mvc.perform(get("/api/knowledge/documents"))
            .andExpect(status().isInternalServerError())
            .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
            .andExpect(content().string(not(containsString("private internal error"))));
    }
}
