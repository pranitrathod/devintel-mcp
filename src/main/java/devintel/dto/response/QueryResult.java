package devintel.dto.response;

import java.util.*;

public record QueryResult(
    String sql,
    Map<String, Object> parameters,
    String explanation,
    boolean preview,
    List<Map<String, Object>> rows,
    int count,
    long elapsedMs) {}
