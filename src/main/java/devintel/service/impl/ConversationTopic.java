package devintel.service.impl;

import java.util.List;

/** A follow-up may use only the last successful question for the same index revision. */
record ConversationTopic(
    long revision, String question, List<String> tables, String key, String value) {}
