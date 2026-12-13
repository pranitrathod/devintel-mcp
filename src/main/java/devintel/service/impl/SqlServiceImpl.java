package devintel.service.impl;

import com.fasterxml.jackson.databind.*;
import devintel.ai.LocalModel;
import devintel.dao.AssetDao;
import devintel.dto.request.QueryPlan;
import devintel.dto.response.*;
import devintel.exception.Problem;
import devintel.service.SqlService;
import devintel.validation.*;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

@Service
public class SqlServiceImpl implements SqlService {
  private final LocalModel model;
  private final AssetDao dao;
  private final SqlCompiler compiler;
  private final ObjectReader reader;

  public SqlServiceImpl(LocalModel model, AssetDao dao, SqlCompiler compiler, ObjectMapper mapper) {
    this.model = model;
    this.dao = dao;
    this.compiler = compiler;
    reader =
        mapper
            .readerFor(QueryPlan.class)
            .with(
                DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES,
                DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
  }

  private static final Pattern UNSAFE =
      Pattern.compile(
          "(?i);|--|/\\*|\\b(insert|update|delete|drop|truncate|alter|grant|revoke|create|call|copy|execute|merge|pg_\\w+|dblink|set_config|lo_import)\\b");
  private static final String RULES =
      """
Translate the question into ONE JSON object. Omit unused keys. No markdown or SQL unless preview.
Use only the schema below. List tables exactly once in connected foreign key order, without schema prefix.
Format: {"tables":["table"],"columns":["table.column"],"filters":[{"column":"table.column","operator":"=","value":"literal"}]}
Omit columns for all details. Filters are AND. Use literal strings, no placeholders. Never omit requested filters.
Optional keys: joinType INNER or LEFT, aggregate COUNT/SUM/AVG/MIN/MAX, measure "*" or table.column,
groupBy one table.column string, havingGreaterThan integer, orderBy table.column or metric, direction ASC or DESC, limit integer, offset integer.
For duplicates group by requested field with COUNT and havingGreaterThan 1.
For CTE, window, subquery or unsupported requests return only {"preview":"SELECT ..."} with actual SQL and declared foreign keys.
For unknown names or unclear relationships return only {"ambiguity":"describe missing information"}.
Schema and foreign keys:
""";

  public QueryResult query(String question) {
    rejectUnsafe(question);
    return query(question, dao.discover());
  }

  public QueryResult query(String question, Catalog schema) {
    rejectUnsafe(question);
    verifyNames(question, schema);
    if (question.matches("(?is)^explain\\s+(select|with)\\b.*")) {
      String explanation =
          model.ask(
              "Explain this SQL against the following schema. Flag missing columns. Never claim it"
                  + " ran. "
                  + schema.describe(),
              question);
      return new QueryResult(
          question.substring(7).strip(), Map.of(), explanation, true, List.of(), 0, 0);
    }
    var analytic = compiler.analytic(schema, question);
    if (analytic.isPresent()) return dao.execute(analytic.get());
    String prompt = RULES + schema.describe();

    QueryPlan plan =
        directRead(question, schema)
            .or(() -> explicitGrouping(question))
            .orElseGet(() -> parse(model.ask(prompt, question)));
    if (plan.ambiguity() != null) throw new Problem("Clarify your request. " + plan.ambiguity());
    if (plan.preview() != null) {
      String preview = plan.preview().strip().replaceFirst(";$", "");
      rejectUnsafe(preview);
      if (!preview.matches("(?is)^(select|with)\\b.*"))
        throw new Problem("Only read queries are supported.");
      return new QueryResult(
          preview,
          Map.of(),
          "Unverified model draft. Check names and relationships. Execution disabled.",
          true,
          List.of(),
          0,
          0);
    }
    if (question.matches("(?is).*\\b(cte|window|subquery|rank|row_number|over)\\b.*"))
      throw new Problem(
          "Complex request requires a preview. Ask for a SQL preview with an explicit CTE or"
              + " window.");
    if (question.matches("(?is).*\\b(where|equals|after|before|between)\\b.*")
        && plan.filters().isEmpty())
      throw new Problem("Model omitted a filter. Specify the exact column and value.");
    if (question.toLowerCase(Locale.ROOT).contains("join") && plan.tables().size() < 2)
      throw new Problem("Model omitted the join. Specify both tables.");
    if (question.matches("(?is).*\\bleft join\\b.*") && !"LEFT".equalsIgnoreCase(plan.joinType()))
      throw new Problem("Model omitted LEFT JOIN.");
    if (question.matches("(?is).*\\b(count|average|sum|duplicate|duplicates)\\b.*")
        && plan.aggregate() == null)
      throw new Problem("Model omitted the aggregate. Specify the function and group column.");
    if (question.matches("(?is).*\\b\\d{4,}\\b.*") && plan.filters().isEmpty())
      throw new Problem("A number in your question was not bound as a filter.");
    for (String name : schema.tables().keySet()) {
      if (Pattern.compile("(?i)\\b" + Pattern.quote(name) + "\\b").matcher(question).find()
          && plan.tables().stream().noneMatch(name::equalsIgnoreCase))
        throw new Problem("The plan omitted requested table " + name + ".");
    }
    return dao.execute(compiler.compile(schema, plan.groundEquality(question)));
  }

  // Resolve explicit table reads without asking a small model to reproduce identifiers or IDs.
  private Optional<QueryPlan> directRead(String question, Catalog catalog) {
    var byId =
        Pattern.compile(
                "(?i)^(?:get|show|fetch|retrieve|give|find) (?:me )?([a-z]+) (?:details for )?(?:id"
                    + " )?([0-9]+)[?.!]?$")
            .matcher(question.strip());
    if (byId.matches()) {
      String key = byId.group(1) + "_id";
      var candidates =
          catalog.tables().entrySet().stream()
              .filter(
                  e ->
                      e.getValue().primaryKey().size() == 1
                          && e.getValue().primaryKey().getFirst().equalsIgnoreCase(key))
              .map(Map.Entry::getKey)
              .toList();
      if (candidates.size() != 1)
        throw new Problem(
            "Specify the table and ID column. No unique primary key matches " + key + ".");
      question = "Show " + candidates.getFirst() + " where " + key + " = " + byId.group(2);
    }
    question = question.replaceFirst("(?i)\\b(where|with|for) ([a-z]+) id\\b", "$1 $2_id");
    var match =
        Pattern.compile(
                "(?i)^(?:(?:can you|please|now|also|then)"
                    + " )*(?:give|show|fetch|get|list|display|retrieve|read|return|pull) (?:me"
                    + " )?(?:all )?(?:the )?(?:(?:rows|records|entries|data|details)"
                    + " )?(?:(?:from|of|in|for) )?(?:the )?(?:table )?([a-z_][a-z0-9_]*)(?:"
                    + " table)?(?: (?:where |with |for )?([a-z_][a-z0-9_]*)\\s*(?:is"
                    + " |=\\s*)?([0-9]+))?[.?]?$")
            .matcher(question.strip());
    if (!match.matches()) return Optional.empty();
    String table = match.group(1);
    if (catalog.tables().keySet().stream().noneMatch(table::equalsIgnoreCase))
      return Optional.empty();
    List<QueryPlan.Filter> filters =
        match.group(2) == null
            ? List.of()
            : List.of(new QueryPlan.Filter(match.group(2), "=", match.group(3)));
    return Optional.of(
        new QueryPlan(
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
            null));
  }

  // An explicit grouping in the question takes priority over a small model's interpretation.
  private Optional<QueryPlan> explicitGrouping(String question) {
    var count =
        Pattern.compile("(?i)^count (?:assets|rows|records) by (\\w+) in (\\w+)[.]?$")
            .matcher(question.strip());
    var grouped =
        Pattern.compile("(?i)^count (?:assets|rows|records) in (\\w+) grouped by (\\w+)[.]?$")
            .matcher(question.strip());
    var duplicate =
        Pattern.compile("(?i)^find duplicate (\\w+) in (\\w+)[.]?$").matcher(question.strip());
    if (count.matches()) return Optional.of(group(count.group(2), count.group(1), null));
    if (grouped.matches()) return Optional.of(group(grouped.group(1), grouped.group(2), null));
    if (duplicate.matches()) return Optional.of(group(duplicate.group(2), duplicate.group(1), 1));
    return Optional.empty();
  }

  private QueryPlan group(String table, String column, Integer threshold) {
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

  private QueryPlan parse(String text) {
    try {
      QueryPlan plan =
          reader.readValue(text.strip().replaceFirst("^```(?:json)?", "").replaceFirst("```$", ""));
      if (plan != null) return plan;
    } catch (java.io.IOException ignored) {
    }
    throw new Problem(
        "Ollama returned an invalid plan. Retry with explicit table and column names.");
  }

  private void verifyNames(String question, Catalog schema) {
    Set<String> known = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
    known.addAll(schema.tables().keySet());
    schema.tables().values().forEach(t -> known.addAll(t.columns().keySet()));
    known.addAll(List.of("row_number", "dense_rank", "current_date"));
    var names = Pattern.compile("(?i)\\b[a-z][a-z0-9]*_[a-z0-9_]+\\b").matcher(question);
    while (names.find())
      if (!known.contains(names.group()))
        throw new Problem(
            "Unknown table or column " + names.group() + ". Check Database Explorer.");
  }

  private void rejectUnsafe(String text) {
    if (UNSAFE.matcher(text).find())
      throw new Problem(
          "Only a single read request is permitted. Writes, comments and administrative commands"
              + " are blocked.");
  }
}
