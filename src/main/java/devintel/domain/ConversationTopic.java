package devintel.domain;

import java.util.List;

/**
 * Follow-ups can refer to one topic only. Never keep query rows or source bodies in the session.
 */
public sealed interface ConversationTopic {
  enum Simple implements ConversationTopic {
    NONE,
    BUILD_GUIDE
  }

  record Incident(String services) implements ConversationTopic {}

  record Project(long revision, String question, List<String> tables, String key, String value)
      implements ConversationTopic {
    public Project {
      tables = List.copyOf(tables);
    }
  }
}
