package devintel.service;

import devintel.domain.ChatTurn;
import devintel.domain.ConversationTopic;

public interface ProjectChat {
  ChatTurn ask(String question, ConversationTopic previous);
}
