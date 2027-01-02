package devintel.service.impl;

import devintel.dao.AssetDao;
import devintel.dto.request.QueryPlan;
import devintel.dto.response.*;
import devintel.exception.Problem;
import devintel.service.SqlService;
import devintel.validation.QueryPlanValidator;
import devintel.validation.SqlCompiler;
import java.util.*;
import org.springframework.stereotype.Service;

@Service
public class SqlServiceImpl implements SqlService {
  private final QueryPlanner planner;
  private final AssetDao dao;
  private final SqlCompiler compiler;

  public SqlServiceImpl(QueryPlanner planner, AssetDao dao, SqlCompiler compiler) {
    this.planner = planner;
    this.dao = dao;
    this.compiler = compiler;
  }

  @Override
  public Catalog catalog() {
    return dao.discover();
  }

  @Override
  public QueryResult query(String question) {
    QueryPlanValidator.rejectUnsafe(question);
    return runReadRequest(question, catalog());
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

    QueryPlan plan = planner.plan(question, schema);
    if (plan.ambiguity() != null) throw new Problem("Clarify your request. " + plan.ambiguity());
    if (plan.preview() != null) return previewOnly(plan.preview());

    QueryPlanValidator.checkRequestedOperations(question, plan, schema);
    var statement = compiler.compile(schema, plan.groundEquality(question));
    return dao.execute(statement);
  }

  private QueryResult explainOnly(String question, Catalog schema) {
    String explanation = planner.explain(question, schema);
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
}
