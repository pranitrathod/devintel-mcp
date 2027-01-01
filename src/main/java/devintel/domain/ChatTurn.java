package devintel.domain;

import devintel.dto.response.ChatReply;

/** The browser receives the reply. Only the next topic stays on the server. */
public record ChatTurn(ChatReply reply, ConversationTopic nextTopic) {
  public static ChatTurn standalone(ChatReply reply) {
    return new ChatTurn(reply, ConversationTopic.Simple.NONE);
  }
}
