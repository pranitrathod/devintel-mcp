package devintel.validation;

import devintel.dto.request.QueryPlan;
import devintel.dto.response.Catalog;
import devintel.exception.Problem;
import java.util.*;
import java.util.regex.Pattern;

/** Check the request before planning and catch missing conditions before compiling SQL. */
public final class QueryPlanValidator {
  private QueryPlanValidator() {}

  private static final Pattern UNSAFE =
      Pattern.compile(
          "(?i);|--|/\\*|\\b(insert|update|delete|drop|truncate|alter|grant|revoke|create|call|copy|execute|merge|pg_\\w+|dblink|set_config|lo_import)\\b");

  public static void rejectUnsafe(String text) {
    if (UNSAFE.matcher(text).find())
      throw new Problem(
          "Only a single read request is permitted. Writes, comments and administrative commands"
              + " are blocked.");
  }

  public static void verifyNames(String question, Catalog schema) {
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

  public static void checkRequestedOperations(String question, QueryPlan plan, Catalog schema) {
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
  }
}
