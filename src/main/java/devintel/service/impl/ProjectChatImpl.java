package devintel.service.impl;

import devintel.ai.LocalModel;
import devintel.config.Target;
import devintel.dao.AssetDao;
import devintel.dto.response.*;
import devintel.entity.SourceUnit;
import devintel.exception.Problem;
import devintel.service.*;
import devintel.util.*;
import jakarta.servlet.http.HttpSession;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class ProjectChatImpl implements ProjectChat {
  private static final String KEY = "projectChat";
  private static final Pattern REFERENCE =
      Pattern.compile(
          "(?i)\\b(?:(?:this|that|the same) tables?|these tables|those tables|it|them)\\b");
  private final ProjectIndex index;
  private final EvidenceSearch search;
  private final LocalModel model;
  private final SourceExplainer explainer;
  private final AssetDao reader;
  private final SqlService sql;
  private final Target target;
  private final IncidentMonitor monitor;
  private final WeatherService weather;
  private final BuildGuide guide;
  private final String displayName;
  private static final Pattern PROFILE_QUESTION =
      Pattern.compile(
          "(?iu)^(?:general:\\s*)?(?:(?:hey|hi|hello)[, ]+)?(?:what(?: is|['’]?s) my (?:full |first"
              + " |display )?name|who am i|(?:do you know|do you remember|tell me|can you tell"
              + " me|can you remember|remember) my name|what do you call me)[?.! ]*$");

  private record Topic(
      long revision, String question, List<String> tables, String key, String value) {}

  public ProjectChatImpl(
      ProjectIndex index,
      EvidenceSearch search,
      LocalModel model,
      AssetDao reader,
      SqlService sql,
      Target target,
      IncidentMonitor monitor,
      WeatherService weather,
      BuildGuide guide,
      @Value("${devintel.display-name:}") String displayName) {
    this.displayName = displayName.strip();
    this.guide = guide;
    this.monitor = monitor;
    this.weather = weather;
    this.index = index;
    this.search = search;
    this.model = model;
    this.explainer = new SourceExplainer(model);
    this.reader = reader;
    this.sql = sql;
    this.target = target;
  }

  public Workspace workspace() {
    var active = index.snapshot();
    var units = active.units();
    var project = active.project();
    return new Workspace(
        units.size(),
        target.database + "." + target.schema,
        project.tables(),
        project.revision,
        target.tables.contains("rm_asset_master"),
        displayName,
        units.stream()
            .filter(
                u ->
                    !u.path.contains("src/test/")
                        && !u.symbol.contains(".")
                        && u.body.contains("@SpringBootApplication"))
            .map(u -> u.symbol.replaceFirst("(Application|App)$", ""))
            .filter(name -> !name.isBlank())
            .sorted()
            .findFirst()
            .orElse(""),
        project.documents.paths(),
        project.endpoints().stream()
            .map(Workspace.Endpoint::from)
            .sorted(Comparator.comparing(Workspace.Endpoint::symbol))
            .toList());
  }

  public ChatReply ask(String question, HttpSession session) {
    var prior = (Topic) session.getAttribute(KEY);
    // Only a successful project turn can establish context for the next lookup.
    session.removeAttribute(KEY);
    question = validateQuestion(question);
    // A local profile is a display preference, not proof of identity.
    String normalized = question.replaceAll("(?U)\\s+", " ");
    if (PROFILE_QUESTION.matcher(normalized).matches()) {
      session.removeAttribute("incidentTopic");
      session.removeAttribute("buildTopic");
      return profileAnswer(normalized);
    }
    boolean aboutBuild =
        BuildGuide.matches(question, Boolean.TRUE.equals(session.getAttribute("buildTopic")));
    session.setAttribute("buildTopic", aboutBuild);
    if (aboutBuild) {
      session.removeAttribute(KEY);
      session.removeAttribute("incidentTopic");
      return guide.answer(question);
    }
    var active = index.snapshot();
    var project = active.project();
    var last = prior != null && prior.revision() == project.revision ? prior : null;
    String incident = (String) session.getAttribute("incidentTopic");
    if (incident != null
        && question.matches(
            "(?i)(how (can (we|i)|to|do (we|i)) fix (it|this|them)|what (is the fix|can be"
                + " fixed)|show (me )?(the )?logs|why|what failed)[?.! ]*"))
      return plain(monitor.report(question + " " + incident));

    ChatRoute route = chooseRoute(question, active, last != null);
    if (route == ChatRoute.INCIDENT) {
      session.setAttribute("incidentTopic", monitor.subject(question));
      return plain(monitor.report(question));
    }
    session.removeAttribute("incidentTopic");
    if (route == ChatRoute.WEATHER) return plain(weather.current(question));
    if (route == ChatRoute.GENERAL) return generalAnswer(question);
    return answerProjectQuestion(question, session, active, last);
  }

  private String validateQuestion(String question) {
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

  private ChatReply profileAnswer(String normalized) {
    if (displayName.isBlank())
      return plain(
          "I don't know your name yet. Set DEVINTEL_DISPLAY_NAME before starting DevIntel.");
    if (normalized.matches("(?i).*\\bfull name.*") && !displayName.contains(" "))
      return plain("I only have your display name, " + displayName + ".");
    return plain("Your name is " + displayName + ".");
  }

  private ChatRoute chooseRoute(String question, ProjectIndex.Snapshot active, boolean followUp) {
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
    if (monitor != null
        && question.matches("(?is).*\\b(up|down|status|healthy|running|failed|failing|logs?)\\b.*")
        && !monitor.subject(question).isEmpty()) return ChatRoute.INCIDENT;
    return ChatRoute.GENERAL;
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
    return plain("General answer • Local Ollama\n" + reply);
  }

  private ChatReply answerProjectQuestion(
      String question, HttpSession session, ProjectIndex.Snapshot active, Topic last) {
    var units = active.units();
    var project = active.project();
    boolean documentQuestion = project.documents.relevant(question);
    boolean sourceOnly = question.regionMatches(true, 0, "code:", 0, 5);
    if (sourceOnly) question = question.substring(5).strip();
    if (sourceOnly && question.startsWith("Explain file ")) {
      String file = question.substring("Explain file ".length());
      var excerpts =
          units.stream()
              .filter(u -> file.equals(u.path))
              .sorted(Comparator.comparingInt(u -> u.firstLine))
              .limit(10)
              .toList();
      if (excerpts.isEmpty()) throw new Problem("This file isn't in the active project.");
      session.setAttribute(KEY, new Topic(project.revision, question, List.of(), null, null));
      return explainFile(question, excerpts, project.documents);
    }
    var intent =
        sourceOnly
                || (documentQuestion
                    && !question.matches("(?is).*\\b(rows?|records?|select|from|where|join)\\b.*"))
            ? new ChatIntent(question, null)
            : ChatIntent.parse(question);
    if (units.isEmpty() && intent.code() != null)
      throw new Problem("Import a project to inspect its source code.");
    if (intent.code() != null
        && intent.data() == null
        && project.documents.present()
        && (documentQuestion
            || (!project.hasJava()
                && !question.matches("(?is).*\\b(apis?|endpoints?|tables?)\\b.*")))) {
      var result = documentAnswer(question, project);
      session.setAttribute(KEY, new Topic(project.revision, question, List.of(), null, null));
      return result;
    }
    return new ProjectAnswer(question, intent, active, last).build(session);
  }

  // Each question has its own working state. Only the final topic goes into the session.
  private final class ProjectAnswer {
    private final String question;
    private final ChatIntent intent;
    private final ProjectIndex.Snapshot active;
    private final ProjectContext project;
    private final Topic last;

    private final List<String> warnings = new ArrayList<>();
    private final Set<SourceUnit> evidence = new LinkedHashSet<>();
    private List<String> tableNames;
    private String codeQuestion;
    private String answer = "";
    private QueryResult data;
    private RequestedId id;
    private List<SourceUnit> path = List.of();
    private boolean walkthrough;
    private boolean explainSource;
    private boolean includeAllTables;

    ProjectAnswer(String question, ChatIntent intent, ProjectIndex.Snapshot active, Topic last) {
      this.question = question;
      this.intent = intent;
      this.active = active;
      this.project = active.project();
      this.last = last;
      this.tableNames = project.mentioned(question, project.tables());
      this.codeQuestion = intent.code();
    }

    ChatReply build(HttpSession session) {
      if (codeQuestion != null) collectSource();
      if (intent.data() != null) collectRecords();

      var citations = List.copyOf(evidence);
      if (codeQuestion != null && !citations.isEmpty()) {
        if (explainSource) {
          answer =
              explainer.explainMatches(
                  codeQuestion, citations, path, walkthrough, data != null, warnings);
        } else if (answer.isBlank()) {
          answer = closestMatch(citations.getFirst());
        }
      }

      if (tableNames.isEmpty() && includeAllTables) tableNames = List.copyOf(project.tables());
      rememberTopic(session);
      return new ChatReply(
          answer, citations, data, target.database + "." + target.schema, tableNames, warnings);
    }

    private void usePreviousTopic() {
      if (!intent.overview()
          && last != null
          && (REFERENCE.matcher(codeQuestion).find()
              || codeQuestion.matches(
                  "(?i).*(this|that|these|those|its|their)"
                      + " (api|method|class|service|records?|rows?|data|values?).*"))) {
        codeQuestion = codeQuestion + " (Previous topic: " + last.question() + ")";
        if (tableNames.isEmpty()) tableNames = last.tables();
      }
    }

    private void collectSource() {
      usePreviousTopic();
      verifySourceRequest(intent.code(), active.units(), tableNames);
      boolean listApis =
          codeQuestion.matches("(?is)^(show|list|give|what|which).*\\b(apis|endpoints)\\b[?. ]*$");
      boolean listTables =
          codeQuestion.matches(
              "(?is)^(?:which|what|list|show|give|get).*\\btables\\b(?: are used| does"
                  + " (?:this|the) project use| are used in this project)?[?. ]*$");
      boolean overview = intent.overview() || project.namedOverview(codeQuestion);
      var classBrief =
          overview ? Optional.<ProjectContext.Overview>empty() : project.classBrief(intent.code());
      overview |= classBrief.isPresent();
      walkthrough =
          overview && classBrief.isEmpty() && codeQuestion.matches("(?is).*\\bworks?\\b.*");

      if (walkthrough) path = project.flow("Trace the main project flow");
      else if (!overview && !listApis && !listTables) path = project.flow(codeQuestion);

      includeAllTables = overview && classBrief.isEmpty();
      explainSource = (!overview || !path.isEmpty()) && !listApis && !listTables;

      if (listApis) {
        answer = listEndpoints(project, evidence);
      } else if (walkthrough && !path.isEmpty()) {
        evidence.addAll(path);
        evidence.addAll(project.brief().evidence());
      } else if (overview) {
        answer = describeOverview(codeQuestion, project, classBrief, evidence, warnings);
      } else if (!path.isEmpty()) {
        evidence.addAll(path);
      } else if (listTables) {
        tableNames = List.copyOf(project.tables());
        evidence.addAll(project.references(tableNames));
        answer = project.summary() + "\n";
      } else {
        try {
          evidence.addAll(findEvidence(active, codeQuestion, tableNames, warnings));
        } catch (Problem problem) {
          if (intent.data() == null) throw problem;
          warnings.add(problem.getMessage());
        }
      }
      if (tableNames.isEmpty() && !overview && !listApis) inferTableFromEvidence();
    }

    private void inferTableFromEvidence() {
      var matches = new ArrayList<String>();
      for (String name : project.tables())
        if (evidence.containsAll(project.references(List.of(name)))) matches.add(name);
      if (matches.size() == 1) tableNames = matches;
    }

    private void collectRecords() {
      try {
        var lookup = lookupRecords(intent.data(), tableNames, last, project);
        data = lookup.result();
        tableNames = lookup.tables();
        id = requestedId(question, lookup);
        var mappings = project.references(tableNames);
        evidence.addAll(mappings);
        if (mappings.isEmpty() && codeQuestion != null)
          warnings.add(
              "No explicit Java mapping found for this result. Verify the configured target.");
        else if (codeQuestion != null)
          answer +=
              "Source references for "
                  + String.join(", ", tableNames)
                  + " are attached. A matching name cannot prove which code wrote a row.\n";
      } catch (Problem problem) {
        if (codeQuestion == null) throw problem;
        warnings.add(problem.getMessage());
      }
    }

    private void rememberTopic(HttpSession session) {
      if (intent.data() != null && (data == null || data.preview())) return;
      String key = id == null ? null : id.column();
      String value = id == null ? null : id.value();
      session.setAttribute(
          KEY, new Topic(project.revision, question, List.copyOf(tableNames), key, value));
    }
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

  private String listEndpoints(ProjectContext project, Set<SourceUnit> evidence) {
    var endpoints = project.endpoints();
    evidence.addAll(endpoints.stream().limit(100).toList());
    return "Static Spring mappings found: "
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
  }

  private String describeOverview(
      String code,
      ProjectContext project,
      Optional<ProjectContext.Overview> classBrief,
      Set<SourceUnit> evidence,
      List<String> warnings) {
    boolean technical =
        code.matches(
            "(?is).*\\b(architecture|technical|layers|structure|structured|built|designed|organized)\\b.*");
    var overviewResult =
        classBrief.orElseGet(() -> technical ? project.overview() : project.brief());
    evidence.addAll(overviewResult.evidence());
    if (overviewResult.needsExplanation()) {
      try {
        return explainer.explain(
                "In everyday language, what can someone do with this code? Give one example"
                    + " from the methods.",
                overviewResult.evidence(),
                false)
            + "\n";
      } catch (Problem unavailable) {
        // Preserve the cited overview when a model response is absent or unsupported.
        if (unavailable.status.is5xxServerError()) warnings.add(unavailable.getMessage());
      }
    }
    return overviewResult.text() + "\n";
  }

  private List<SourceUnit> findEvidence(
      ProjectIndex.Snapshot active, String code, List<String> names, List<String> warnings) {
    float[] embedding = null;
    try {
      embedding = active.queryVector(model, code);
    } catch (Problem unavailable) {
      warnings.add("Using text and call links only. " + unavailable.getMessage());
    }
    var ranked = search.find(active.declarations(), code, embedding);
    return active.project().focus(ranked, names);
  }

  private record Lookup(QueryResult result, Catalog catalog, List<String> tables) {}

  private Lookup lookupRecords(
      String request, List<String> names, Topic last, ProjectContext project) {
    if (REFERENCE.matcher(request).find()) {
      var candidates = names.isEmpty() && last != null ? last.tables() : names;
      if (candidates.size() != 1)
        throw new Problem(
            "Which table do you mean? Specify one table name. " + String.join(", ", candidates));
      request = REFERENCE.matcher(request).replaceAll(candidates.getFirst());
    }
    var catalog = reader.discover();
    var explicit = project.mentioned(request, catalog.tables().keySet());
    verifyAvailableTables(project.mentioned(request, project.tables()), explicit);
    if (request.matches("(?i).*\\b(his|her|their|its|belonging to this|for this)\\b.*")) {
      request = relatedRecords(request, last, explicit, catalog);
    }
    var data = sql.query(request, catalog);
    return new Lookup(data, catalog, project.mentioned(data.sql(), catalog.tables().keySet()));
  }

  private void verifyAvailableTables(List<String> sourceTables, List<String> explicit) {
    for (String name : sourceTables)
      if (explicit.stream().noneMatch(name::equalsIgnoreCase))
        throw new Problem(
            "Source references "
                + name
                + " but it is unavailable in "
                + target.database
                + "."
                + target.schema
                + ". Check the configured database and allowlist.");
  }

  private String relatedRecords(
      String request, Topic last, List<String> explicit, Catalog catalog) {
    if (last == null || last.key() == null || explicit.size() != 1)
      throw new Problem("Specify the related table and the ID to look up.");
    var child = explicit.getFirst();
    var links =
        catalog.links().stream()
            .filter(
                f ->
                    f.parent().equals(last.tables().getFirst())
                        && f.referenced().equals(last.key())
                        && f.child().equals(child))
            .toList();
    if (links.size() != 1
        || !request.matches(
            "(?i)(?:show|get|list|fetch)(?: me)? (?:his|her|their|its) "
                + Pattern.quote(child)
                + "[.?]?"))
      throw new Problem("Specify the exact relationship and filter for this follow-up.");
    return "Show " + child + " where " + links.getFirst().column() + " = " + last.value();
  }

  private record RequestedId(String column, String value) {}

  // Only remember a numeric primary key explicitly supplied by the user.
  private RequestedId requestedId(String question, Lookup lookup) {
    var result = lookup.result();
    if (result.preview() || lookup.tables().size() != 1 || result.parameters().size() != 1)
      return null;
    var table = lookup.catalog().tables().get(lookup.tables().getFirst());
    if (table.primaryKey().size() != 1) return null;
    String column = table.primaryKey().getFirst();
    if (!result.sql().contains("." + quote(column) + " = :p0")) return null;
    String value = String.valueOf(result.parameters().get("p0"));
    if (!value.matches("[0-9]+")
        || !Pattern.compile("\\b" + value + "\\b").matcher(question).find()) return null;
    return new RequestedId(column, value);
  }

  private String closestMatch(SourceUnit first) {
    return "Closest source match · "
        + first.symbol
        + " [1]\n"
        + first.path
        + " · lines "
        + first.firstLine
        + "–"
        + first.lastLine;
  }

  private ChatReply documentAnswer(String question, ProjectContext project) {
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

  private ChatReply explainFile(String question, List<SourceUnit> excerpts, TextSources docs) {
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

  private ChatReply plain(String text) {
    return new ChatReply(text, List.of(), null, "", List.of(), List.of());
  }

  private String quote(String identifier) {
    return "\"" + identifier + "\"";
  }
}
