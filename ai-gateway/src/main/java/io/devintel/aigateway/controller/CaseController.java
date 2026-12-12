package io.devintel.aigateway.controller;

import io.devintel.aigateway.dto.CaseDtos.Batch;
import io.devintel.aigateway.dto.CaseDtos.Case;
import io.devintel.aigateway.dto.CaseFeedDto;
import io.devintel.aigateway.dto.RunbookAnswer;
import io.devintel.aigateway.service.CaseService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ai/cases")
public class CaseController {
    private final CaseService caseService;

    public CaseController(CaseService caseService) {
        this.caseService = caseService;
    }

    @GetMapping
    public CaseFeedDto list() {
        return caseService.list();
    }

    @PostMapping
    public Case ingest(@RequestHeader("Idempotency-Key") UUID id,
                       @Valid @RequestBody Batch batch) {
        return caseService.ingest(id, batch);
    }

    @PostMapping("/{id}/rca")
    public RunbookAnswer report(@PathVariable String id) {
        return caseService.report(id);
    }
}
