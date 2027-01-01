package devintel.dto.request;

import java.util.List;

public record QueryPlan(
    List<String> tables,
    List<String> columns,
    List<Filter> filters,
    String joinType,
    String aggregate,
    String measure,
    String groupBy,
    Integer havingGreaterThan,
    String orderBy,
    String direction,
    Integer limit,
    Integer offset,
    String preview,
    String ambiguity) {
  public record Filter(String column, String operator, String value) {}

  public static QueryPlan read(String table, List<Filter> filters) {
    return new QueryPlan(
        List.of(table),
        List.of(),
        filters,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null);
  }

  public static QueryPlan join(List<String> tables, List<String> columns, Filter filter) {
    return new QueryPlan(
        tables,
        columns,
        List.of(filter),
        "INNER",
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null);
  }

  public static QueryPlan countBy(String table, String column, Integer threshold) {
    return new QueryPlan(
        List.of(table),
        List.of(),
        List.of(),
        null,
        "COUNT",
        "*",
        column,
        threshold,
        "metric",
        "DESC",
        null,
        null,
        null,
        null);
  }

  // A small model can copy a single requested ID onto every foreign key in a join.
  // Only normalize a single, explicit equality followed by an optional projection.
  public QueryPlan groundEquality(String question) {
    if (tables.size() < 2 || filters.size() < 2) return this;
    var exact =
        java.util.regex.Pattern.compile(
                "(?i)\\b(?:for|where)\\s+([a-z_][a-z0-9_.]*)\\s+(?:(?:is|=)\\s+)?([0-9]+)(?:\\.\\s*show"
                    + " [a-z_][a-z_., ]*)?\\.?$")
            .matcher(question.strip());
    if (!exact.find()) return this;
    String field = exact.group(1), value = exact.group(2);
    for (Filter filter : filters)
      if (!value.equals(filter.value()) || !"=".equals(filter.operator())) return this;
    return new QueryPlan(
        tables,
        columns,
        List.of(new Filter(field, "=", value)),
        joinType,
        aggregate,
        measure,
        groupBy,
        havingGreaterThan,
        orderBy,
        direction,
        limit,
        offset,
        preview,
        ambiguity);
  }

  public QueryPlan {
    tables = tables == null ? List.of() : List.copyOf(tables);
    columns = columns == null ? List.of() : List.copyOf(columns);
    filters = filters == null ? List.of() : List.copyOf(filters);
  }
}
