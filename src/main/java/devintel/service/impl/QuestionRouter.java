package devintel.service.impl;

import devintel.config.Target;
import devintel.domain.ChatTurn;
import devintel.domain.ConversationTopic.Incident;
import devintel.dto.response.ChatReply;
import devintel.exception.Problem;
import devintel.service.CurrentUser;
import devintel.service.IncidentMonitor;
import devintel.service.ProjectIndex;
import devintel.util.ChatRoute;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public final class QuestionRouter {
  private final CurrentUser currentUser;
  private final Target target;
  private final IncidentMonitor monitor;

  public QuestionRouter(CurrentUser currentUser, Target target, IncidentMonitor monitor) {
    this.currentUser = currentUser;
    this.target = target;
    this.monitor = monitor;
  }

  private static final Pattern PROFILE_QUESTION =
      Pattern.compile(
          "(?iu)^(?:general:\\s*)?(?:(?:hey|hi|hello)[, ]+)?(?:what(?: is|['’]?s) my (?:full |first"
              + " |display )?name|who am i|(?:do you know|do you remember|tell me|can you tell"
              + " me|can you remember|remember) my name|what do you call me)[?.! ]*$");

  boolean isProfileQuestion(String question) {
    return PROFILE_QUESTION.matcher(question.replaceAll("(?U)\\s+", " ")).matches();
  }

  boolean isIncidentFollowUp(String question) {
    return question.matches(
        "(?i)(how (can (we|i)|to|do (we|i)) fix (it|this|them)|what (is the fix|can be"
            + " fixed)|show (me )?(the )?logs|why|what failed)[?.! ]*");
  }

  ChatTurn incidentAnswer(String question, Incident previous) {
    Incident subject = previous == null ? new Incident(monitor.subject(question)) : previous;
    String request = previous == null ? question : question + " " + subject.services();
    return new ChatTurn(ChatReply.text(monitor.report(request)), subject);
  }

  String validateQuestion(String question) {
    question = question.strip().replaceFirst("(?i)^dev[ -]?intell?,\\s+", "");
    if (question.matches("(?is)(?:(?:general|code):)?[\\s\\p{Z}\\p{Cf}?.!]*"))
      throw new Problem("Enter a question, for example ‘Which services failed?’");
    if (question.matches(
        "(?is)^(?:please )?(?:drop|delete|alter|truncate|update|insert|grant|revoke)\\b.*"))
      throw new Problem(
          "This workspace is read-only. Ask for records or use Code: to inspect a write"
              + " operation.");
    return question;
  }

  ChatReply profileAnswer(String normalized) {
    String displayName = currentUser.username();
    if (normalized.matches("(?i).*\\bfull name.*") && !displayName.contains(" "))
      return ChatReply.text("I only have your display name, " + displayName + ".");
    return ChatReply.text("Your name is " + displayName + ".");
  }

  ChatRoute chooseRoute(String question, ProjectIndex.Snapshot active, boolean followUp) {
    ChatRoute route = ChatRoute.choose(question, active.units(), followUp);
    if (route != ChatRoute.GENERAL || question.regionMatches(true, 0, "general:", 0, 8))
      return route;

    var project = active.project();
    boolean aboutSite =
        !project.hasJava()
            && project.documents.present()
            && question.matches("(?i).*(this site|this page|this program|this tool).*");
    if (project.documents.relevant(question)
        || aboutSite
        || !project.mentioned(question, target.tables).isEmpty()) return ChatRoute.PROJECT;
    if (question.matches("(?is).*\\b(up|down|status|healthy|running|failed|failing|logs?)\\b.*")
        && !monitor.subject(question).isEmpty()) return ChatRoute.INCIDENT;
    return ChatRoute.GENERAL;
  }
}
