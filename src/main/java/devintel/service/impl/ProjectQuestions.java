package devintel.service.impl;

import devintel.config.Target;
import devintel.domain.ChatTurn;
import devintel.domain.ConversationTopic.Project;
import devintel.dto.response.ChatReply;
import devintel.dto.response.SourceExcerpt;
import devintel.exception.Problem;
import devintel.service.ProjectIndex.Snapshot;
import devintel.util.ChatIntent;
import devintel.util.ProjectContext;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import org.springframework.stereotype.Component;

/** Only an explicit request for records can reach the configured database. */
@Component
public final class ProjectQuestions {
  private final DocumentQuestions documents;
  private final CodeQuestions code;
  private final RecordLookup records;
  private final Target target;

  ProjectQuestions(
      DocumentQuestions documents, CodeQuestions code, RecordLookup records, Target target) {
    this.documents = documents;
    this.code = code;
    this.records = records;
    this.target = target;
  }

  ChatTurn answer(String input, Snapshot active, Project previous) {
    var project = active.project();
    boolean sourceOnly = input.regionMatches(true, 0, "code:", 0, 5);
    String question = sourceOnly ? input.substring(5).strip() : input;
    if (sourceOnly && question.startsWith("Explain file ")) {
      var reply = explainFile(question, active);
      return remember(question, project, reply, null);
    }

    var intent = classify(question, sourceOnly, project);
    if (intent.code() != null && active.units().isEmpty()) {
      throw new Problem("Import a project to inspect its source code.");
    }
    if (intent.data() == null && useDocuments(question, project)) {
      return remember(question, project, documents.answer(question, project), null);
    }

    var tables = project.mentioned(question, project.tables());
    if (intent.code() == null) {
      return readRecords(
          question, intent.data(), project, previous, CodeQuestions.Result.empty(tables));
    }
    var source = code.answer(intent, active, tables, previous);
    if (intent.data() == null) {
      return remember(question, project, sourceReply(source, source.warnings()), null);
    }
    return readRecords(question, intent.data(), project, previous, source);
  }

  private ChatIntent classify(String question, boolean sourceOnly, ProjectContext project) {
    boolean mentionsRecords =
        question.matches("(?is).*\\b(rows?|records?|select|from|where|join)\\b.*");
    if (sourceOnly || (project.documents.relevant(question) && !mentionsRecords)) {
      return new ChatIntent(question, null);
    }
    return ChatIntent.parse(question);
  }

  private boolean useDocuments(String question, ProjectContext project) {
    if (!project.documents.present()) return false;
    if (project.documents.relevant(question)) return true;
    return !project.hasJava() && !question.matches("(?is).*\\b(apis?|endpoints?|tables?)\\b.*");
  }

  private ChatReply explainFile(String question, Snapshot active) {
    String file = question.substring("Explain file ".length());
    var excerpts =
        active.units().stream()
            .filter(unit -> file.equals(unit.path))
            .sorted(Comparator.comparingInt(unit -> unit.firstLine))
            .limit(10)
            .toList();
    if (excerpts.isEmpty()) throw new Problem("This file isn't in the active project.");
    return documents.explainFile(question, excerpts, active.project().documents);
  }

  private ChatTurn readRecords(
      String question,
      String request,
      ProjectContext project,
      Project previous,
      CodeQuestions.Result source) {
    var warnings = new ArrayList<>(source.warnings());
    RecordLookup.Lookup lookup;
    try {
      lookup = records.find(request, source.tables(), previous, project);
    } catch (Problem failure) {
      if (source.evidence().isEmpty()) throw failure;
      warnings.add(failure.getMessage());
      return ChatTurn.standalone(sourceReply(source, warnings));
    }

    var mappings = project.references(lookup.tables());
    var evidence = new LinkedHashSet<>(source.evidence());
    evidence.addAll(mappings);
    String answer = source.text();
    if (!source.evidence().isEmpty()) {
      answer += "\n\nSource evidence and query results are shown separately.";
      if (mappings.isEmpty()) {
        warnings.add(
            "No explicit Java mapping found for this result. Verify the configured target.");
      } else {
        answer += " A matching table name cannot prove which code wrote a row.";
      }
    }
    var reply =
        new ChatReply(
            answer,
            SourceExcerpt.fromAll(evidence),
            lookup.result(),
            target.qualifiedName(),
            lookup.tables(),
            warnings);
    if (lookup.result().preview()) return ChatTurn.standalone(reply);
    return remember(question, project, reply, records.requestedId(question, lookup));
  }

  private ChatReply sourceReply(CodeQuestions.Result source, List<String> warnings) {
    return new ChatReply(
        source.text(),
        SourceExcerpt.fromAll(source.evidence()),
        null,
        target.qualifiedName(),
        source.tables(),
        warnings);
  }

  private ChatTurn remember(
      String question, ProjectContext project, ChatReply reply, RecordLookup.RequestedId id) {
    var topic =
        new Project(
            project.revision,
            question,
            reply.tables(),
            id == null ? null : id.column(),
            id == null ? null : id.value());
    return new ChatTurn(reply, topic);
  }
}
