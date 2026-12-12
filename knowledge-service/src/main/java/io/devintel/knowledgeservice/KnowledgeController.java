package io.devintel.knowledgeservice;

import java.util.List;
import io.devintel.knowledgeservice.dto.KnowledgeDto.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/knowledge")
class KnowledgeController {
    private final KnowledgeService service;

    KnowledgeController(KnowledgeService service) {
        this.service = service;
    }

    @PostMapping("/documents")
    @ResponseStatus(HttpStatus.ACCEPTED)
    Receipt upload(@RequestBody Upload request) {
        return service.submit(request);
    }

    @GetMapping("/documents")
    List<Document> documents() {
        return service.documents();
    }

    @PostMapping("/search")
    List<Hit> search(@RequestBody Search request) {
        return service.search(request);
    }
}
