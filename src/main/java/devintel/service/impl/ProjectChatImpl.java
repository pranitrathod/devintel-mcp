package devintel.service.impl;

import devintel.ai.LanguageModel;
import devintel.domain.ChatTurn;
import devintel.domain.ConversationTopic;
import devintel.domain.ConversationTopic.Incident;
import devintel.domain.ConversationTopic.Project;
import devintel.domain.ConversationTopic.Simple;
import devintel.dto.response.ChatReply;
import devintel.service.BuildGuide;
import devintel.service.ProjectChat;
import devintel.service.ProjectIndex;
import devintel.service.WeatherService;
import devintel.util.ChatRoute;
import org.springframework.stereotype.Service;

@Service
public class ProjectChatImpl implements ProjectChat {
  private final ProjectIndex index;
  private final ProjectQuestions projects;
  private final QuestionRouter router;
  private final BuildGuide guide;
  private final WeatherService weather;
  private final LanguageModel model;

  public ProjectChatImpl(
      ProjectIndex index,
      ProjectQuestions projects,
      QuestionRouter router,
      BuildGuide guide,
      WeatherService weather,
      LanguageModel model) {
    this.index = index;
    this.projects = projects;
    this.router = router;
    this.guide = guide;
    this.weather = weather;
    this.model = model;
  }

  @Override
  public ChatTurn ask(String input, ConversationTopic previous) {
    String question = router.validateQuestion(input);

    if (router.isProfileQuestion(question)) {
      return ChatTurn.standalone(router.profileAnswer(question));
    }
    if (BuildGuide.matches(question, previous == Simple.BUILD_GUIDE)) {
      return new ChatTurn(guide.answer(question), Simple.BUILD_GUIDE);
    }
    if (previous instanceof Incident incident && router.isIncidentFollowUp(question)) {
      return router.incidentAnswer(question, incident);
    }

    var snapshot = index.snapshot();
    Project followUp =
        previous instanceof Project topic && topic.revision() == snapshot.project().revision
            ? topic
            : null;
    ChatRoute route = router.chooseRoute(question, snapshot, followUp != null);
    return switch (route) {
      case PROJECT -> projects.answer(question, snapshot, followUp);
      case INCIDENT -> router.incidentAnswer(question, null);
      case WEATHER -> ChatTurn.standalone(ChatReply.text(weather.current(question)));
      case GENERAL -> ChatTurn.standalone(generalAnswer(question));
    };
  }

  private ChatReply generalAnswer(String question) {
    String reply =
        model.ask(
            "Give the answer first. Default to one to three short sentences. Skip introductions,"
                + " restating the question and generic advice. Never guess personal details or"
                + " use placeholders like [Your Name]. Use one concrete example when useful. You"
                + " are a local model without live data, source code, incident reports or"
                + " database access in this mode. Never invent current facts or project details."
                + " For workspace questions suggest the Code: prefix.",
            question.replaceFirst("(?i)^general: *", ""));
    return ChatReply.text("General answer • Local Ollama\n" + reply);
  }
}
