package devintel.service;

import devintel.dto.response.ChatReply;
import jakarta.servlet.http.HttpSession;

public interface ProjectChat {
  devintel.dto.response.Workspace workspace();

  ChatReply ask(String question, HttpSession session);
}
