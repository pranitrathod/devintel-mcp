package io.devintel.aigateway.controller;

import io.devintel.aigateway.dto.CodeExplanationRequest;
import io.devintel.aigateway.dto.CodeExplanationResponse;
import io.devintel.aigateway.service.CodeExplanationService;
import jakarta.validation.Valid;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

@Profile("!demo")
@RestController
@RequestMapping("/api/ai/code")
public class CodeAssistantController {
    private final CodeExplanationService explanationService;

    public CodeAssistantController(CodeExplanationService explanationService) {
        this.explanationService = explanationService;
    }

    @PostMapping("/explain")
    public CodeExplanationResponse explain(@Valid @RequestBody CodeExplanationRequest request) {
        return explanationService.explain(request);
    }
}
