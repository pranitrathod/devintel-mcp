package devintel.service.impl;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import devintel.ai.LanguageModel;
import devintel.dto.request.QueryPlan;
import devintel.dto.response.Catalog;
import devintel.exception.Problem;
import java.io.IOException;
import org.springframework.stereotype.Component;

/** Build a candidate plan. This class has no database connection or execution permissions. */
@Component
final class QueryPlanner {
  private final LanguageModel model;
  private final ObjectReader planReader;

  QueryPlanner(LanguageModel model, ObjectMapper mapper) {
    this.model = model;
    planReader =
        mapper
            .readerFor(QueryPlan.class)
            .with(
                DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES,
                DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
  }

  QueryPlan plan(String question, Catalog schema) {
    return SqlQuestionParser.parse(question, schema).orElseGet(() -> askForPlan(question, schema));
  }

  String explain(String question, Catalog schema) {
    return model.ask(
        "Explain this SQL against the following schema. Flag missing columns. Never claim it ran. "
            + schema.describe(),
        question);
  }

  private QueryPlan askForPlan(String question, Catalog schema) {
    String response = model.ask(RULES + schema.describe(), question);
    if (response == null || response.isBlank()) throw invalidPlan();
    String json = response.strip();
    if (json.startsWith("```") && json.endsWith("```") && json.length() >= 6) {
      json = json.substring(3, json.length() - 3).replaceFirst("(?i)^json", "").strip();
    }
    try {
      QueryPlan plan = planReader.readValue(json);
      if (plan == null) throw invalidPlan();
      return plan;
    } catch (IOException invalidJson) {
      // Never pass raw model output or the user's question into an error response.
      throw invalidPlan();
    }
  }

  private Problem invalidPlan() {
    return new Problem(
        "Ollama returned an invalid plan. Retry with explicit table and column names.");
  }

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
}
