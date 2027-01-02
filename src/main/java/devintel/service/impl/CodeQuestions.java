package devintel.service.impl;

import devintel.ai.SourceEmbeddings;
import devintel.domain.ConversationTopic.Project;
import devintel.entity.SourceUnit;
import devintel.exception.Problem;
import devintel.service.ProjectIndex;
import devintel.util.ChatIntent;
import devintel.util.EvidenceSearch;
import devintel.util.ProjectContext;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
final class CodeQuestions {
  private final EvidenceSearch search;
  private final SourceEmbeddings embeddings;
  private final SourceExplainer explainer;

  CodeQuestions(EvidenceSearch search, SourceEmbeddings embeddings, SourceExplainer explainer) {
    this.search = search;
    this.embeddings = embeddings;
    this.explainer = explainer;
  }

  record Result(
      String text, List<SourceUnit> evidence, List<String> tables, List<String> warnings) {
    static Result empty(List<String> tables) {
      return new Result("", List.of(), tables, List.of());
    }
  }

  Result answer(
      ChatIntent intent, ProjectIndex.Snapshot active, List<String> tables, Project previous) {
    String question = intent.code();
    var project = active.project();
    if (previous != null && !intent.overview() && refersToPreviousQuestion(question)) {
      question += " (Previous topic: " + previous.question() + ")";
      if (tables.isEmpty()) tables = previous.tables();
    }
    verifySourceRequest(intent.code(), active.units(), tables);
    if (asksForEndpoints(question)) return listEndpoints(project, tables);
    if (asksForTables(question)) return listTables(project);

    if (intent.overview() || project.namedOverview(question)) {
      return describeProject(question, project, tables);
    }
    var classBrief = project.classBrief(intent.code());
    if (classBrief.isPresent()) return describeOverview(classBrief.get(), tables);

    var path = project.flow(question);
    if (!path.isEmpty()) return explainPath(question, project, path, tables, false);

    return explainSearchResults(question, active, tables, intent.data() != null);
  }

  private Result listTables(ProjectContext project) {
    var names = List.copyOf(project.tables());
    var evidence = List.copyOf(project.references(names));
    return new Result(project.summary() + "\n", evidence, names, List.of());
  }

  private Result describeProject(String question, ProjectContext project, List<String> tables) {
    if (tables.isEmpty()) tables = List.copyOf(project.tables());
    if (question.matches("(?is).*\\bworks?\\b.*")) {
      var path = project.flow("Trace the main project flow");
      if (!path.isEmpty()) return explainPath(question, project, path, tables, true);
    }
    boolean technical =
        question.matches(
            "(?is).*\\b(architecture|technical|layers|structure|structured|built|designed|organized)\\b.*");
    return describeOverview(technical ? project.overview() : project.brief(), tables);
  }

  private Result explainPath(
      String question,
      ProjectContext project,
      List<SourceUnit> path,
      List<String> tables,
      boolean walkthrough) {
    var evidence = new LinkedHashSet<>(path);
    if (walkthrough) evidence.addAll(project.brief().evidence());
    if (tables.isEmpty()) tables = inferSingleTable(project, evidence);
    var citations = List.copyOf(evidence);
    var warnings = new ArrayList<String>();
    String text = explainer.explainMatches(question, citations, path, walkthrough, warnings);
    return new Result(text, citations, tables, warnings);
  }

  private Result explainSearchResults(
      String question,
      ProjectIndex.Snapshot active,
      List<String> tables,
      boolean alsoRequestedRecords) {
    var warnings = new ArrayList<String>();
    List<SourceUnit> matches;
    try {
      matches = findEvidence(active, question, tables, warnings);
    } catch (Problem problem) {
      if (!alsoRequestedRecords) throw problem;
      warnings.add(problem.getMessage());
      return new Result("", List.of(), tables, warnings);
    }
    if (tables.isEmpty()) tables = inferSingleTable(active.project(), matches);
    String text =
        matches.isEmpty()
            ? ""
            : explainer.explainMatches(question, matches, List.of(), false, warnings);
    return new Result(text, matches, tables, warnings);
  }

  private boolean asksForEndpoints(String question) {
    return question.matches("(?is)^(show|list|give|what|which).*\\b(apis|endpoints)\\b[?. ]*$");
  }

  private boolean refersToPreviousQuestion(String question) {
    return RecordLookup.refersToPreviousTable(question)
        || question.matches(
            "(?i).*(this|that|these|those|its|their)"
                + " (api|method|class|service|records?|rows?|data|values?).*");
  }

  private boolean asksForTables(String question) {
    return question.matches(
        "(?is)^(?:which|what|list|show|give|get).*\\btables\\b(?: are used| does (?:this|the)"
            + " project use| are used in this project)?[?. ]*$");
  }

  private List<String> inferSingleTable(ProjectContext project, Collection<SourceUnit> evidence) {
    var matches = new ArrayList<String>();
    for (String name : project.tables()) {
      var references = project.references(List.of(name));
      if (!references.isEmpty() && evidence.containsAll(references)) matches.add(name);
    }
    return matches.size() == 1 ? matches : List.of();
  }

  private void verifySourceRequest(String code, List<SourceUnit> units, List<String> names) {
    EvidenceSearch.verifySymbols(units, code);
    var table =
        Pattern.compile("(?i)^(?:where is|where do we use|which .* use) ([a-z0-9]+_\\w+)")
            .matcher(code);
    if (table.find() && names.isEmpty()) {
      var identifier = Pattern.compile("(?i)\\b" + Pattern.quote(table.group(1)) + "\\b");
      if (units.stream().noneMatch(u -> identifier.matcher(u.body).find()))
        throw new Problem(
            "No matching reference to "
                + table.group(1)
                + " in this Java index. Check the table name and project.");
    }
  }

  private Result listEndpoints(ProjectContext project, List<String> tables) {
    var endpoints = project.endpoints();
    var evidence = endpoints.stream().limit(100).toList();
    String text =
        "Static Spring mappings found: "
            + endpoints.size()
            + ". Showing up to 100. Expand source references for the annotations.\n"
            + evidence.stream()
                .map(
                    u ->
                        u.symbol
                            + " · "
                            + u.body
                                .lines()
                                .filter(l -> l.contains("Mapping"))
                                .findFirst()
                                .orElse("")
                                .strip())
                .collect(java.util.stream.Collectors.joining("\n"));
    return new Result(text, evidence, tables, List.of());
  }

  private Result describeOverview(ProjectContext.Overview overview, List<String> tables) {
    var warnings = new ArrayList<String>();
    String text = overview.text();
    if (overview.needsExplanation()) {
      try {
        text =
            explainer.explain(
                "In everyday language, what can someone do with this code? Give one example from"
                    + " the methods.",
                overview.evidence(),
                false);
      } catch (Problem unavailable) {
        // Keep the cited overview if the model is unavailable or cannot substantiate its answer.
        if (unavailable.status.is5xxServerError()) warnings.add(unavailable.getMessage());
      }
    }
    return new Result(text + "\n", List.copyOf(overview.evidence()), tables, warnings);
  }

  private List<SourceUnit> findEvidence(
      ProjectIndex.Snapshot active, String code, List<String> names, List<String> warnings) {
    float[] embedding = null;
    try {
      embedding = active.queryVector(embeddings, code);
    } catch (Problem unavailable) {
      warnings.add("Using text and call links only. " + unavailable.getMessage());
    }
    var ranked = search.find(active.declarations(), code, embedding);
    return active.project().focus(ranked, names);
  }
}
