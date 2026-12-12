package io.devintel.aigateway.controller;

import io.devintel.aigateway.dto.RunbookQuestion;
import io.devintel.aigateway.dto.RunbookAnswer;
import io.devintel.aigateway.service.RunbookService;
import jakarta.validation.Valid;
import io.devintel.aigateway.service.TableQuestionService;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

@Profile("!demo")
@RestController
@RequestMapping("/api/ai")
public class ChatController {
    private final RunbookService runbookService;

    private final TableQuestionService tables;

    public ChatController(RunbookService runbookService, TableQuestionService tables) {
        this.tables = tables;
        this.runbookService = runbookService;
    }

    @PostMapping("/chat")
    public RunbookAnswer answer(@Valid @RequestBody RunbookQuestion request,
            @RequestHeader(value="Authorization", defaultValue="") String authorization) {
        if (TableQuestionService.matches(request.question())) {
            var preview = tables.answer(request.question(), authorization);
            return new RunbookAnswer(preview.message() + "\n" + preview.rows(),
                preview.source() + " " + preview.readAt(), "table_preview", "Direct database result");
        }
        return runbookService.answer(request);
    }
}
