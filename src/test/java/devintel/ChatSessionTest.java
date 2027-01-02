package devintel;

import static org.junit.jupiter.api.Assertions.*;

import devintel.domain.ChatTurn;
import devintel.domain.ConversationTopic;
import devintel.dto.response.ChatReply;
import devintel.exception.Problem;
import devintel.service.ChatSession;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class ChatSessionTest {
  @Test
  void failedQuestionClearsThePreviousTopicAndReleasesTheSession() {
    var session =
        new ChatSession(
            (question, previous) -> {
              if (question.equals("missing")) throw new Problem("Unknown table");
              return new ChatTurn(
                  ChatReply.text(previous.toString()), ConversationTopic.Simple.BUILD_GUIDE);
            });

    session.ask("How was DevIntel built?");
    assertThrows(Problem.class, () -> session.ask("missing"));
    assertEquals("NONE", session.ask("follow-up").answer());
    assertEquals("BUILD_GUIDE", session.ask("follow-up").answer());
    session.clear();
    assertEquals("NONE", session.ask("follow-up").answer());
  }

  @Test
  void simultaneousTabsCannotOverwriteAnInFlightAnswer() throws Exception {
    var started = new CountDownLatch(1);
    var finish = new CountDownLatch(1);
    var session =
        new ChatSession(
            (question, previous) -> {
              started.countDown();
              try {
                assertTrue(finish.await(5, TimeUnit.SECONDS));
              } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new AssertionError(interrupted);
              }
              return ChatTurn.standalone(ChatReply.text(question));
            });
    try (var worker = Executors.newSingleThreadExecutor()) {
      var result = worker.submit(() -> session.ask("original"));
      try {
        assertTrue(started.await(5, TimeUnit.SECONDS));
        assertEquals(
            HttpStatus.CONFLICT, assertThrows(Problem.class, () -> session.ask("other")).status);
        assertEquals(HttpStatus.CONFLICT, assertThrows(Problem.class, session::clear).status);
      } finally {
        finish.countDown();
      }
      assertEquals("original", result.get(5, TimeUnit.SECONDS).answer());
      assertEquals("retry", session.ask("retry").answer());
    }
  }
}
