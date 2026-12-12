package devintel.controller;

import devintel.dto.request.Question;
import devintel.dto.response.ChatReply;
import devintel.service.ProjectChat;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/chat")
public class ChatController {
  private final ProjectChat chat;

  public ChatController(ProjectChat chat) {
    this.chat = chat;
  }

  @GetMapping
  public devintel.dto.response.Workspace workspace() {
    return chat.workspace();
  }

  @PostMapping
  public ChatReply ask(@Valid @RequestBody Question input, HttpSession session) {
    return chat.ask(input.question().strip(), session);
  }

  @DeleteMapping
  public void clear(HttpSession session) {
    session.invalidate();
  }
}
