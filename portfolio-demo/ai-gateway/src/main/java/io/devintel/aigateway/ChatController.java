package io.devintel.aigateway;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/ai")
class ChatController {

    private static final int MAX_QUESTION_LENGTH = 2_000;
    private final InvestigationService investigations;

    ChatController(InvestigationService investigations) {
        this.investigations = investigations;
    }

    @PostMapping("/chat")
    InvestigationResult answer(@RequestBody Question request) {
        String question = request.question();
        if (question == null || question.isBlank()
                || question.length() > MAX_QUESTION_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Enter a question of 1 to 2000 characters.");
        }

        return investigations.investigate(question.strip());
    }

    record Question(String question) {}
}
