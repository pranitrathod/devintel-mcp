package devintel.service;

import devintel.domain.ChatTurn;
import devintel.domain.ConversationTopic;
import devintel.dto.response.ChatReply;
import devintel.exception.Problem;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.context.annotation.SessionScope;

@Component
@SessionScope
public class ChatSession {
  private final ProjectChat chat;
  private final AtomicBoolean busy = new AtomicBoolean();
  private ConversationTopic previous = ConversationTopic.Simple.NONE;

  public ChatSession(ProjectChat chat) {
    this.chat = chat;
  }

  public ChatReply ask(String question) {
    startTurn();
    try {
      // Consume the topic before processing so a failed read cannot authorize a stale follow-up.
      ConversationTopic context = previous;
      previous = ConversationTopic.Simple.NONE;
      ChatTurn turn = chat.ask(question, context);
      previous = turn.nextTopic();
      return turn.reply();
    } finally {
      busy.set(false);
    }
  }

  public void clear() {
    startTurn();
    try {
      previous = ConversationTopic.Simple.NONE;
    } finally {
      busy.set(false);
    }
  }

  private void startTurn() {
    if (!busy.compareAndSet(false, true)) {
      throw new Problem(
          HttpStatus.CONFLICT, "Wait for the current question to finish, then retry.");
    }
  }
}
