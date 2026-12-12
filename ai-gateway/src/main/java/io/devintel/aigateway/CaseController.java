package io.devintel.aigateway;

import jakarta.validation.Valid;

import java.util.Map;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;
import io.devintel.aigateway.Correlation.*;

@RestController
@RequestMapping("/api/ai/cases")
class CaseController {
    private final CaseService service;

    CaseController(CaseService service) {
        this.service = service;
    }

    @GetMapping
    CaseFeedDto list() {
        return service.list();
    }

    @PostMapping
    Case ingest(@RequestHeader("Idempotency-Key") UUID id, @Valid @RequestBody Batch batch) {
        return service.ingest(id, batch);
    }

    @PostMapping("/{id}/rca")
    Map<String, String> report(@PathVariable String id) {
        return service.report(id);
    }
}
