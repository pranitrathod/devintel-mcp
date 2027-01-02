package io.devintel.knowledgeservice;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/knowledge")
class KnowledgeController {
    private final KnowledgeService service;
    KnowledgeController(KnowledgeService service) { this.service = service; }
    record Upload(String title, String text) {}
    record Search(String query, Integer topK) {}

    @PostMapping("/documents") @ResponseStatus(HttpStatus.ACCEPTED)
    Map<String,Object> upload(@RequestBody Upload request) {
        if (request.title() == null || request.title().isBlank() || request.title().length() > 200 ||
            request.text() == null || request.text().isBlank() || request.text().length() > 50000)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Title and text required (max 200 / 50000 characters)");
        UUID id = service.submit(request.title(), request.text());
        return Map.of("id", id, "status", "PENDING");
    }
    @GetMapping("/documents") List<Map<String,Object>> documents() { return service.documents(); }
    @PostMapping("/search") List<KnowledgeService.Hit> search(@RequestBody Search request) {
        if (request.query() == null || request.query().isBlank() || request.query().length() > 2000)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Query required (max 2000 characters)");
        return service.search(request.query(), Math.max(1, Math.min(10, request.topK() == null ? 5 : request.topK())));
    }
}