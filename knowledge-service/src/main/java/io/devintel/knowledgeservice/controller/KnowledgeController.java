package io.devintel.knowledgeservice.controller;

import io.devintel.knowledgeservice.service.KnowledgeService;

import java.util.List;
import jakarta.validation.Valid;
import io.devintel.knowledgeservice.dto.UploadDocumentRequest;
import io.devintel.knowledgeservice.dto.DocumentReceipt;
import io.devintel.knowledgeservice.dto.DocumentResponse;
import io.devintel.knowledgeservice.dto.SearchRequest;
import io.devintel.knowledgeservice.dto.SearchHitResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/knowledge")
public class KnowledgeController {
    private final KnowledgeService service;

    public KnowledgeController(KnowledgeService service) {
        this.service = service;
    }

    @PostMapping("/documents")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public DocumentReceipt upload(@Valid @RequestBody UploadDocumentRequest request) {
        return service.submit(request);
    }

    @GetMapping("/documents")
    public List<DocumentResponse> documents() {
        return service.documents();
    }

    @PostMapping("/search")
    public List<SearchHitResponse> search(@Valid @RequestBody SearchRequest request) {
        return service.search(request);
    }
}
