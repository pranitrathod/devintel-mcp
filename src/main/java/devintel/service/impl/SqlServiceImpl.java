package devintel.service.impl;

import com.fasterxml.jackson.databind.*;
import devintel.ai.LocalModel;
import devintel.dao.AssetDao;
import devintel.dto.request.QueryPlan;
import devintel.dto.response.*;
import devintel.exception.Problem;
import devintel.service.SqlService;
import devintel.validation.QueryPlanValidator;
import devintel.validation.SqlCompiler;
import java.io.IOException;
import java.util.*;
import org.springframework.stereotype.Service;

@Service
public class SqlServiceImpl implements SqlService {
  private final LocalModel model;
  private final AssetDao dao;
  private final SqlCompiler compiler;
  private final ObjectReader planReader;

  public SqlServiceImpl(LocalModel model, AssetDao dao, SqlCompiler compiler, ObjectMapper mapper) {
    this.model = model;
    this.dao = dao;
    this.compiler = compiler;
    planReader =
        mapper
            .readerFor(QueryPlan.class)
            .with(
                DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES,
                DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
  }

  @Override
  public QueryResult query(String question) {
    QueryPlanValidator.rejectUnsafe(question);
    return runReadRequest(question, dao.discover());
  }

  @Override
  public QueryResult query(String question, Catalog schema) {
    QueryPlanValidator.rejectUnsafe(question);
    return runReadRequest(question, schema);
  }

  private QueryResult runReadRequest(String question, Catalog schema) {
    QueryPlanValidator.verifyNames(question, schema);
    if (question.matches("(?is)^explain\\s+(select|with)\\b.*")) {
      return explainOnly(question, schema);
    }

    var analytic = compiler.analytic(schema, question);
    if (analytic.isPresent()) return dao.execute(analytic.get());

    QueryPlan plan =
        SqlQuestionParser.parse(question, schema).orElseGet(() -> askForPlan(question, schema));
    if (plan.ambiguity() != null) throw new Problem("Clarify your request. " + plan.ambiguity());
    if (plan.preview() != null) return previewOnly(plan.preview());

    QueryPlanValidator.checkRequestedOperations(question, plan, schema);
    var statement = compiler.compile(schema, plan.groundEquality(question));
    return dao.execute(statement);
  }

  private QueryResult explainOnly(String question, Catalog schema) {
    String explanation =
        model.ask(
            "Explain this SQL against the following schema. Flag missing columns. Never claim it"
                + " ran. "
                + schema.describe(),
            question);
    return new QueryResult(
        question.substring(7).strip(), Map.of(), explanation, true, List.of(), 0, 0);
  }

  private QueryResult previewOnly(String draft) {
    String preview = draft.strip().replaceFirst(";$", "");
    QueryPlanValidator.rejectUnsafe(preview);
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

  private QueryPlan askForPlan(String question, Catalog schema) {
    String response = model.ask(RULES + schema.describe(), question);
    String json = response.strip().replaceFirst("^```(?:json)?", "").replaceFirst("```$", "");
    try {
      QueryPlan plan = planReader.readValue(json);
      if (plan != null) return plan;
    } catch (IOException invalidJson) {
      // Malformed JSON and a JSON null both mean the model supplied no usable plan.
    }
    throw new Problem(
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
