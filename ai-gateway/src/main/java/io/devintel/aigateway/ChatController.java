package io.devintel.aigateway;

import jakarta.validation.Valid;

import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

@Profile("!demo")
@RestController
@RequestMapping("/api/ai")
class ChatController {
    private final RunbookService service;

    ChatController(RunbookService service) {
        this.service = service;
    }

    @PostMapping("/chat")
    Map<String, String> answer(@Valid @RequestBody RunbookService.Question request) {
        return service.answer(request);
    }
}
