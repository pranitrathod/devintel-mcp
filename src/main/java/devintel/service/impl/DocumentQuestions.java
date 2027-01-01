package devintel.service.impl;

import devintel.dto.response.ChatReply;
import devintel.entity.SourceUnit;
import devintel.exception.Problem;
import devintel.util.ChatIntent;
import devintel.util.ProjectContext;
import devintel.util.SourceFlow;
import devintel.util.TextSources;
import java.util.List;

/** Answer from text excerpts even when the model is unavailable. */
final class DocumentQuestions {
  private final SourceExplainer explainer;

  DocumentQuestions(SourceExplainer explainer) {
    this.explainer = explainer;
  }

  ChatReply answer(String question, ProjectContext project) {
    var docs = project.documents;
    if (new ChatIntent(question, null).overview()
        || docs.webOverview(question)
        || question.matches(
            "(?is).*\\b(files|folders|tech stack|languages|this site|project structure)\\b.*")) {
      var overview = docs.overview(question);
      String summary = overview.text();
      if (overview.needsExplanation()) {
        try {
          summary = explainer.explain(question, overview.evidence(), false) + "\n\n" + summary;
        } catch (Problem unavailable) {
          summary += "\nNo verified summary available. Open a file to inspect its contents.";
        }
      }
      return new ChatReply(summary, overview.evidence(), null, "", List.of(), List.of());
    }
    var excerpts = docs.find(question);
    return explainFile(question, excerpts, docs);
  }

  ChatReply explainFile(String question, List<SourceUnit> excerpts, TextSources docs) {
    String fallback =
        excerpts.getFirst().textSource() ? docs.facts(excerpts) : SourceFlow.fallback(excerpts);
    if (question.matches(
        "(?is).*\\b(list|show|which|what"
            + " (?:is|are)|where)\\b.*\\b(stylesheets?|links?|scripts?|images?|headings?|forms?|buttons?|pages?|title|css)\\b.*"))
      return new ChatReply(fallback, excerpts, null, "", List.of(), List.of());
    try {
      return new ChatReply(
          explainer.explain(question, excerpts, false), excerpts, null, "", List.of(), List.of());
    } catch (Problem unavailable) {
      return new ChatReply(
          fallback,
          excerpts,
          null,
          "",
          List.of(),
          unavailable.status.is5xxServerError() ? List.of(unavailable.getMessage()) : List.of());
    }
  }
}
