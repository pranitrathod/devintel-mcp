package io.devintel.aigateway.controller;

import io.devintel.aigateway.dto.RunbookQuestion;
import io.devintel.aigateway.dto.RunbookAnswer;
import io.devintel.aigateway.service.RunbookService;
import jakarta.validation.Valid;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

@Profile("!demo")
@RestController
@RequestMapping("/api/ai")
public class ChatController {
    private final RunbookService runbookService;

    public ChatController(RunbookService runbookService) {
        this.runbookService = runbookService;
    }

    @PostMapping("/chat")
    public RunbookAnswer answer(@Valid @RequestBody RunbookQuestion request) {
        return runbookService.answer(request);
    }
}
