package devintel.dto.response;

import devintel.entity.SourceUnit;
import java.util.List;

public record ChatReply(
    String answer,
    List<SourceUnit> evidence,
    QueryResult data,
    String database,
    List<String> tables,
    List<String> warnings) {}
