package devintel.service.impl;

import devintel.dto.request.QueryPlan;
import devintel.dto.response.Catalog;
import devintel.exception.Problem;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/** Recognizes common reads that need no model call. */
final class SqlQuestionParser {
  private SqlQuestionParser() {}

  private static final Pattern LOOKUP_BY_ID =
      Pattern.compile(
          "(?i)^(?:get|show|fetch|retrieve|give|find) (?:me )?(?<entity>[a-z]+) (?:details for"
              + " )?(?:id )?(?<id>[0-9]+)[?.!]?$");

  // Example: "Please show me all rows from assets where asset_id = 42".
  private static final String PREFIX = "(?:(?:can you|please|now|also|then) )*";
  private static final String READ_VERB =
      "(?:give|show|fetch|get|list|display|retrieve|read|return|pull) ";
  private static final String ROWS =
      "(?:me )?(?:all )?(?:the )?(?:(?:rows|records|entries|data|details) )?";
  private static final String TABLE =
      "(?:(?:from|of|in|for) )?(?:the )?(?:table )?(?<table>[a-z_][a-z0-9_]*)(?: table)?";
  private static final String FILTER =
      "(?: (?:where |with |for )?(?<column>[a-z_][a-z0-9_]*)\\s*(?:is |=\\s*)?(?<value>[0-9]+))?";
  private static final Pattern TABLE_READ =
      Pattern.compile("(?i)^" + PREFIX + READ_VERB + ROWS + TABLE + FILTER + "[.?]?$");

  private static final Pattern COUNT_BY =
      Pattern.compile("(?i)^count (?:assets|rows|records) by (\\w+) in (\\w+)[.]?$");
  private static final Pattern GROUPED_COUNT =
      Pattern.compile("(?i)^count (?:assets|rows|records) in (\\w+) grouped by (\\w+)[.]?$");
  private static final Pattern DUPLICATES =
      Pattern.compile("(?i)^find duplicate (\\w+) in (\\w+)[.]?$");

  private static final String NAME = "[a-z_][a-z0-9_]*";
  private static final String FIELD = "(?:" + NAME + "\\.)?" + NAME;
  private static final Pattern JOIN_BY_ID =
      Pattern.compile(
          "(?i)^join (?<tables>"
              + NAME
              + " with "
              + NAME
              + "(?: and "
              + NAME
              + ")*)"
              + " (?:for|where) (?<column>"
              + FIELD
              + ") (?:is |= ?)?(?<id>[0-9]+)"
              + "(?:\\. show (?<fields>"
              + FIELD
              + "(?:(?: and |, ?)"
              + FIELD
              + ")*))?\\.?$");

  static Optional<QueryPlan> parse(String question, Catalog catalog) {
    String request = expandIdLookup(question.strip(), catalog);
    var read = parseTableRead(request, catalog);
    if (read.isPresent()) return read;
    if (request.regionMatches(true, 0, "join ", 0, 5)) return parseJoin(request);
    return parseGrouping(request);
  }

  // Only parse explicit names. SqlCompiler still has to prove every relationship from metadata.
  private static Optional<QueryPlan> parseJoin(String request) {
    var match = JOIN_BY_ID.matcher(request);
    if (!match.matches()) return Optional.empty();
    var tables = List.of(match.group("tables").split("(?i) with | and "));
    String fields = match.group("fields");
    List<String> columns = fields == null ? List.of() : List.of(fields.split("(?i) and |, ?"));
    var filter = new QueryPlan.Filter(match.group("column"), "=", match.group("id"));
    return Optional.of(QueryPlan.join(tables, columns, filter));
  }

  // "Show asset 42" requires exactly one table with asset_id as its only primary key.
  private static String expandIdLookup(String question, Catalog catalog) {
    var match = LOOKUP_BY_ID.matcher(question);
    if (!match.matches()) return question;

    String key = match.group("entity") + "_id";
    String table = null;
    for (var entry : catalog.tables().entrySet()) {
      var primaryKey = entry.getValue().primaryKey();
      if (primaryKey.size() != 1 || !primaryKey.getFirst().equalsIgnoreCase(key)) continue;
      if (table != null) throw ambiguousKey(key);
      table = entry.getKey();
    }
    if (table == null) throw ambiguousKey(key);
    return "Show " + table + " where " + key + " = " + match.group("id");
  }

  private static Problem ambiguousKey(String key) {
    return new Problem(
        "Specify the table and ID column. No unique primary key matches " + key + ".");
  }

  private static Optional<QueryPlan> parseTableRead(String question, Catalog catalog) {
    question = question.replaceFirst("(?i)\\b(where|with|for) ([a-z]+) id\\b", "$1 $2_id");
    var match = TABLE_READ.matcher(question);
    if (!match.matches()) return Optional.empty();

    String table = match.group("table");
    if (catalog.tables().keySet().stream().noneMatch(table::equalsIgnoreCase))
      return Optional.empty();

    String column = match.group("column");
    if (column == null) return Optional.of(QueryPlan.read(table, List.of()));
    var filter = new QueryPlan.Filter(column, "=", match.group("value"));
    return Optional.of(QueryPlan.read(table, List.of(filter)));
  }

  private static Optional<QueryPlan> parseGrouping(String question) {
    var count = COUNT_BY.matcher(question);
    if (count.matches())
      return Optional.of(QueryPlan.countBy(count.group(2), count.group(1), null));

    var grouped = GROUPED_COUNT.matcher(question);
    if (grouped.matches())
      return Optional.of(QueryPlan.countBy(grouped.group(1), grouped.group(2), null));

    var duplicate = DUPLICATES.matcher(question);
    if (duplicate.matches())
      return Optional.of(QueryPlan.countBy(duplicate.group(2), duplicate.group(1), 1));
    return Optional.empty();
  }
}
