package devintel.dto.response;

import devintel.entity.SourceUnit;
import java.util.List;

public record ChatReply(
    String answer,
    List<SourceExcerpt> evidence,
    QueryResult data,
    String database,
    List<String> tables,
    List<String> warnings) {
  public ChatReply {
    evidence = List.copyOf(evidence);
    tables = List.copyOf(tables);
    warnings = List.copyOf(warnings);
  }

  public static ChatReply text(String answer) {
    return new ChatReply(answer, List.of(), null, "", List.of(), List.of());
  }

  public static ChatReply cited(String answer, List<SourceUnit> evidence, List<String> warnings) {
    return new ChatReply(answer, SourceExcerpt.fromAll(evidence), null, "", List.of(), warnings);
  }
}
