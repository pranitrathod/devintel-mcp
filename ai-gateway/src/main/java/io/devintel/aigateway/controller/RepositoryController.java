package io.devintel.aigateway.controller;

import io.devintel.aigateway.dto.CodeGraphDtos.Graph;
import io.devintel.aigateway.service.RepositoryService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ai/code")
public class RepositoryController {
    private final RepositoryService repositoryService;

    public RepositoryController(RepositoryService repositoryService) {
        this.repositoryService = repositoryService;
    }

    @GetMapping
    public Graph snapshot() {
        return repositoryService.snapshot();
    }

    @PostMapping
    public Graph ingest(@RequestParam String repo) {
        return repositoryService.ingest(repo);
    }
}
