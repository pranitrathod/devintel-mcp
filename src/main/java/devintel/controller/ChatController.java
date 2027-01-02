package devintel.controller;

import devintel.dto.request.Question;
import devintel.dto.response.ChatReply;
import devintel.dto.response.Workspace;
import devintel.service.ChatSession;
import devintel.service.WorkspaceService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/chat")
public class ChatController {
  private final ChatSession conversation;
  private final WorkspaceService workspace;

  public ChatController(ChatSession conversation, WorkspaceService workspace) {
    this.conversation = conversation;
    this.workspace = workspace;
  }

  @GetMapping
  public Workspace workspace() {
    return workspace.current();
  }

  @PostMapping
  public ChatReply ask(@Valid @RequestBody Question input) {
    return conversation.ask(input.question());
  }

  @DeleteMapping
  public void clear() {
    conversation.clear();
  }
}
