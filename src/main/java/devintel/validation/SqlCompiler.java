package devintel.validation;

import devintel.dto.request.QueryPlan;
import devintel.dto.response.Catalog;
import devintel.dto.response.Catalog.Link;
import devintel.exception.Problem;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.springframework.stereotype.Component;

@Component
public class SqlCompiler {
  public StatementPlan compile(Catalog catalog, QueryPlan plan) {
    return new Compilation(catalog, plan).build();
  }

  // These shapes have a fixed grammar. No user text is interpolated before catalog resolution.
  public Optional<StatementPlan> analytic(Catalog catalog, String question) {
    var ranking =
        java.util.regex.Pattern.compile(
                "(?i)^show a cte using row_number over each (\\w+) ordered by (\\w+) on"
                    + " (\\w+)[.]?$")
            .matcher(question.strip());
    if (ranking.matches()) {
      String table = resolve(ranking.group(3), catalog.tables().keySet(), "table");
      var columns = catalog.tables().get(table).columns().keySet();
      String partition = quote(resolve(ranking.group(1), columns, "partition column"));
      String order = quote(resolve(ranking.group(2), columns, "order column"));
      String sql =
          """
          WITH ranked AS (
            SELECT *, ROW_NUMBER() OVER (PARTITION BY %s ORDER BY %s) AS devintel_rank
            FROM %s.%s
          )
          SELECT * FROM ranked ORDER BY %s, devintel_rank LIMIT 100
          """
              .formatted(partition, order, quote(catalog.schema()), quote(table), partition);
      return Optional.of(
          new StatementPlan(
              sql,
              Map.of(),
              "Number rows within each " + partition + " in ascending " + order + " order."));
    }
    var comparison =
        java.util.regex.Pattern.compile("(?i)^show (\\w+) where (\\w+) is above average[.]?$")
            .matcher(question.strip());
    if (comparison.matches()) {
      String table = resolve(comparison.group(1), catalog.tables().keySet(), "table");
      var columns = catalog.tables().get(table).columns();
      String field = resolve(comparison.group(2), columns.keySet(), "column");
      if (!Set.of("int2", "int4", "int8", "numeric", "float4", "float8")
          .contains(columns.get(field))) throw new Problem("Average requires a numeric column.");
      String source = quote(catalog.schema()) + "." + quote(table);
      String sql =
          "SELECT * FROM "
              + source
              + " WHERE "
              + quote(field)
              + " > (SELECT AVG("
              + quote(field)
              + ") FROM "
              + source
              + ") LIMIT 100";
      return Optional.of(
          new StatementPlan(
              sql, Map.of(), "Return rows above the overall average of " + field + "."));
    }
    return Optional.empty();
  }

  private static class Compilation {
    final Catalog catalog;
    final QueryPlan plan;
    final Set<String> joined = new LinkedHashSet<>();
    final Map<String, Object> params = new LinkedHashMap<>();

    Compilation(Catalog catalog, QueryPlan plan) {
      this.catalog = catalog;
      this.plan = plan;
    }

    StatementPlan build() {
      if (plan.tables().isEmpty() || plan.tables().size() > 8)
        throw new Problem("Specify one to eight allowed tables.");
      String from = fromClause();
      String group = empty(plan.groupBy()) ? null : column(plan.groupBy()).sql();
      String function = choice(plan.aggregate(), "", "COUNT", "SUM", "AVG", "MIN", "MAX");
      String aggregate = aggregateExpression(function);
      String select = selectColumns(group, aggregate);
      String sql = "SELECT " + select + "\nFROM " + from;
      sql += whereClause();
      if (group != null) sql += "\nGROUP BY " + group;
      if (plan.havingGreaterThan() != null) sql += "\nHAVING " + aggregate + " > :threshold";
      sql += orderByClause(!function.isEmpty());

      int limit = plan.limit() == null ? 100 : Math.min(plan.limit(), 100);
      int offset = plan.offset() == null ? 0 : plan.offset();
      if (limit < 1 || offset < 0 || offset > 100000)
        throw new Problem("Limit must be positive and offset between 0 and 100000.");
      sql += "\nLIMIT " + limit + " OFFSET " + offset;
      return new StatementPlan(sql, params, describe(function, group, limit));
    }

    private String aggregateExpression(String function) {
      if (function.isEmpty()) return "";
      String measure = plan.measure();
      if (empty(measure) || measure.equals("*")) {
        if (!function.equals("COUNT")) throw new Problem("Select a numeric measure.");
        return "COUNT(*)";
      }
      return function + "(" + column(measure).sql() + ")";
    }

    private String selectColumns(String group, String aggregate) {
      if (!aggregate.isEmpty()) {
        if (plan.havingGreaterThan() != null) params.put("threshold", plan.havingGreaterThan());
        String prefix = group == null ? "" : group + ", ";
        return prefix + aggregate + " AS metric";
      }
      if (group != null || plan.havingGreaterThan() != null)
        throw new Problem("Grouping requires an aggregate.");

      boolean allColumns = plan.columns().isEmpty() || plan.columns().equals(List.of("*"));
      if (allColumns && joined.size() == 1) return "*";

      // Include table names in aliases so joined columns with the same name stay distinct.
      List<String> fields = new ArrayList<>();
      if (allColumns) {
        for (String table : joined) {
          for (String name : catalog.tables().get(table).columns().keySet()) {
            fields.add(column(table + "." + name).aliased());
          }
        }
      } else {
        for (String name : plan.columns()) fields.add(column(name).aliased());
      }
      return String.join(", ", fields);
    }

    private String whereClause() {
      List<String> predicates = new ArrayList<>();
      for (var filter : plan.filters()) {
        Column field = column(filter.column());
        String operator =
            choice(filter.operator(), "=", "<>", ">", ">=", "<", "<=", "LIKE", "ILIKE");
        String key = "p" + predicates.size();
        params.put(key, convert(filter.value(), field.type()));
        predicates.add(field.sql() + " " + operator + " :" + key);
      }
      return predicates.isEmpty() ? "" : "\nWHERE " + String.join(" AND ", predicates);
    }

    private String orderByClause(boolean hasAggregate) {
      if (empty(plan.orderBy())) return "";
      boolean sortByMetric = hasAggregate && "metric".equalsIgnoreCase(plan.orderBy());
      String sort = sortByMetric ? "metric" : column(plan.orderBy()).sql();
      return "\nORDER BY " + sort + " " + choice(plan.direction(), "ASC", "DESC");
    }

    private String describe(String function, String group, int limit) {
      String action = "Read rows";
      if (!function.isEmpty()) {
        action = function + " " + Objects.toString(plan.measure(), "*");
        if (group != null) action += " per " + group;
      }
      return "%s from %s. %d bound filters. Up to %d rows."
          .formatted(action, String.join(", ", joined), plan.filters().size(), limit);
    }

    private String fromClause() {
      String join = choice(plan.joinType(), "INNER", "LEFT");
      StringBuilder result = new StringBuilder();
      for (String raw : plan.tables()) {
        String table = resolve(raw, catalog.tables().keySet(), "table");
        if (joined.contains(table))
          throw new Problem("Repeated table or self-join requires a preview.");
        if (joined.isEmpty()) {
          result.append(qualified(table));
        } else {
          Link link = findJoinKey(table);
          String child = quote(link.child()) + "." + quote(link.column());
          String parent = quote(link.parent()) + "." + quote(link.referenced());
          result.append("\n%s JOIN %s ON %s = %s".formatted(join, qualified(table), child, parent));
        }
        joined.add(table);
      }
      return result.toString();
    }

    private Link findJoinKey(String table) {
      List<Link> candidates = new ArrayList<>();
      for (Link link : catalog.links()) {
        boolean joinsParent = table.equals(link.child()) && joined.contains(link.parent());
        boolean joinsChild = table.equals(link.parent()) && joined.contains(link.child());
        if (joinsParent || joinsChild) candidates.add(link);
      }
      if (candidates.size() != 1)
        throw new Problem(
            "No unique foreign key between "
                + table
                + " and "
                + joined
                + ". Specify the intermediate tables or clarify the relationship.");
      return candidates.getFirst();
    }

    String qualified(String table) {
      return quote(catalog.schema()) + "." + quote(table);
    }

    record Column(String table, String name, String type) {
      String sql() {
        return quote(table) + "." + quote(name);
      }

      String aliased() {
        return sql() + " AS " + quote(table + "__" + name);
      }
    }

    Column column(String raw) {
      if (empty(raw)) throw new Problem("Column is missing.");
      List<Column> matches = new ArrayList<>();
      for (String table : joined)
        catalog
            .tables()
            .get(table)
            .columns()
            .forEach(
                (name, type) -> {
                  if (name.equalsIgnoreCase(raw) || (table + "." + name).equalsIgnoreCase(raw))
                    matches.add(new Column(table, name, type));
                });
      if (matches.size() != 1)
        throw new Problem(
            "Unknown or ambiguous column. Specify table.column from Database Explorer.");
      return matches.getFirst();
    }
  }

  static String resolve(String raw, Collection<String> options, String kind) {
    var matches = options.stream().filter(x -> x.equalsIgnoreCase(raw)).toList();
    if (matches.size() != 1)
      throw new Problem("Unknown or ambiguous " + kind + ". Check Database Explorer.");
    return matches.getFirst();
  }

  static boolean empty(String s) {
    return s == null || s.isBlank();
  }

  static String choice(String raw, String... options) {
    return empty(raw) ? options[0] : resolve(raw, List.of(options), "operation");
  }

  static String quote(String name) {
    if (!name.matches("[A-Za-z_][A-Za-z0-9_]*")) throw new Problem("Unsupported identifier.");
    return "\"" + name + "\"";
  }

  static Object convert(String value, String type) {
    if (value == null || value.length() > 500)
      throw new Problem("Provide a non-null filter value up to 500 characters.");
    try {
      return switch (type) {
        case "int2", "int4", "int8" -> Long.valueOf(value);
        case "numeric", "decimal", "float4", "float8" -> new BigDecimal(value);
        case "date" -> LocalDate.parse(value);
        case "uuid" -> UUID.fromString(value);
        case "timestamp" ->
            java.sql.Timestamp.valueOf(value.length() == 10 ? value + " 00:00:00" : value);
        case "varchar", "text", "bpchar" -> value;
        default -> throw new Problem("Unsupported filter type. Use a preview.");
      };
    } catch (IllegalArgumentException | java.time.DateTimeException e) {
      throw new Problem("Invalid filter value for " + type + ". Use YYYY-MM-DD for dates.");
    }
  }
}
