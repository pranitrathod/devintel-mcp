package devintel.service;

import devintel.dto.response.ChatReply;
import devintel.entity.SourceUnit;
import devintel.exception.Problem;
import devintel.util.JavaAnalyzer;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

/** Reviewed explanations tied to declarations in this build, independent of the imported index. */
@Service
public class BuildGuide {
  private static final Pattern NAME = Pattern.compile("(?i)\\bdev[ -]?intell?(?:ai)?\\b");
  private static final List<String> FILES =
      List.of(
          "DevIntel",
          "controller/ChatController",
          "service/impl/SourceServiceImpl",
          "service/impl/ProjectChatImpl",
          "service/impl/SqlServiceImpl",
          "util/EvidenceSearch",
          "util/JavaAnalyzer",
          "ai/LocalModel",
          "dao/impl/PostgresDao",
          "service/IncidentMonitor",
          "service/HealthEndpoints",
          "util/ChatRoute",
          "repository/SourceRepository");

  private final JavaAnalyzer analyzer;
  private final String model;
  private Map<String, SourceUnit> index;

  public BuildGuide(
      JavaAnalyzer analyzer, @Value("${spring.ai.ollama.chat.options.model}") String model) {
    this.analyzer = analyzer;
    this.model = model;
  }

  public static boolean matches(String question, boolean previous) {
    String q = question.toLowerCase(Locale.ROOT).strip();
    if (q.startsWith("code:") || q.startsWith("general:")) return false;
    q = q.replaceFirst("^dev[ -]?intell?, +", "");
    if (NAME.matcher(q).find()) return true;
    if (q.matches(
        "(?s).*(who are you|what are you|how (were you (built|made|developed)|do you work)|your"
            + " (architecture|tech stack|model))\\b.*")) return true;
    return previous
        && q.matches(
            "(?s).*(\\b(it|its|your)\\b|what about|tell me more|elaborate|explain further).*")
        && !q.matches("(?s).*\\b(imported|project|repository|table|weather|failed services)\\b.*");
  }

  public ChatReply answer(String question) {
    String q = question.toLowerCase(Locale.ROOT);
    var response = new Explanation(evidence());
    // Check named technologies against the actual Maven file before accepting a premise.
    var dependency =
        Pattern.compile(
                "\\b(?:built (?:using|with)|depends? on|uses?|using) ([a-z][a-z0-9-]+)[?.! ]*$")
            .matcher(q);
    if (dependency.find()) {
      String name = dependency.group(1);
      if (!Set.of(
                  "it",
                  "you",
                  "this",
                  "that",
                  "work",
                  "ai",
                  "sql",
                  "rag",
                  "embeddings",
                  "jdbc",
                  "jpa",
                  "java",
                  "maven")
              .contains(name)
          && !response.index.get("pom.xml").body.toLowerCase(Locale.ROOT).contains(name)) {
        response.add(
            "I can't verify that dependency. The Maven file contains no direct reference to “"
                + name
                + "”. This check does not cover transitive dependencies or external services.",
            "pom.xml");
        return response.reply();
      }
    }
    if (q.matches(
        "(?s).*\\b(who"
            + " (built|created|made|developed)|when|cost|revenue|benchmarks?|accuracy|latency|throughput)\\b.*"))
      return response.reply();
    if (q.matches(
        "(?s).*\\b(database|postgres|postgresql|sql|read.only|jdbc|queries|query|injection|safety|security)\\b.*")) {
      response.add(
          "DevIntel stores the Java source index through Spring Data JPA. The target PostgreSQL"
              + " database is accessed separately through JDBC.",
          "SourceServiceImpl.index",
          "SourceRepository",
          "PostgresDao.read");
      response.add(
          "DevIntel discovers the target schema first. It handles some requests directly and can"
              + " ask the local model for a structured plan. Unverified previews return without"
              + " execution.",
          "SqlServiceImpl.query");
      response.add(
          "The JDBC reader checks role privileges, starts a read-only transaction and binds"
              + " parameters. Results are capped at 100 rows with a five-second query timeout.",
          "PostgresDao.read",
          "PostgresDao.execute");
    } else if (q.matches("(?s).*\\b(incidents?|monitoring|monitor|rca|failures?|logs?)\\b.*")) {
      response.add(
          "DevIntel runs three checks and logs state changes. Demo mode checks controlled inputs."
              + " With configured health URLs it checks HTTP responses instead.",
          "IncidentMonitor.probe",
          "HealthEndpoints.probe");
      response.add(
          "The report uses recorded observations and suggested checks. A failed HTTP probe alone"
              + " cannot establish an internal root cause.",
          "IncidentMonitor.report");
    } else if (q.matches(
        "(?s).*\\b(rag|index|indexing|search|retrieval|embeddings?|source|parse|analyze|analyse|codebase|github)\\b.*")) {
      response.source();
      response.add(
          "Search ranks symbols, source text and static call links. Embeddings are optional. A call"
              + " link indicates a possible dependency. Runtime execution remains unverified.",
          "EvidenceSearch.find",
          "LocalModel.embed");
    } else if (q.matches(
        "(?s).*\\b(model|llm|ollama|qwen|inference|hallucinations?|routing|chat)\\b.*")) {
      response.add(
          "DevIntel routes questions by topic. General answers have no project evidence. This build"
              + " guide uses reviewed explanations and bundled source.",
          "ChatRoute.choose",
          "ProjectChatImpl.ask");
      response.ai(model);
    } else if ((q.matches(
                "(?s).*\\b(built|build|made|created|developed|implemented|architecture|stack|technologies|technology|microservices|work|works|overview|purpose|features|designed|more|elaborate)\\b.*")
            && !q.matches("(?s).*\\b(who|when|cost|revenue|users|benchmarks?)\\b.*"))
        || q.matches(
            "(what is|what's|tell me about|describe|explain) dev[ -]?intell?[?.! ]*|who are you[?.!"
                + " ]*|what are you[?.! ]*")) {
      response.add(
          "DevIntel helps developers trace imported Java code, query a connected database and"
              + " investigate service checks. It is a single Java 21 Spring Boot application built"
              + " with Maven. The chat controller accepts a question and passes it to the chat"
              + " service.",
          "pom.xml",
          "DevIntel.main",
          "ChatController.ask");
      response.source();
      response.ai(model);
      response.add(
          "For database questions it discovers schema metadata, validates query plans and reads"
              + " PostgreSQL through JDBC. The incident monitor records changes in service checks.",
          "SqlServiceImpl.query",
          "PostgresDao.execute",
          "IncidentMonitor.probe");
    }
    return response.reply();
  }

  private synchronized Map<String, SourceUnit> evidence() {
    if (index != null) return index;
    var files = new LinkedHashMap<String, String>();
    for (String file : FILES) {
      String path = "src/main/java/devintel/" + file + ".java";
      files.put(path, read(path));
    }
    var result = new HashMap<String, SourceUnit>();
    for (var unit : analyzer.parse(files)) result.put(unit.symbol, unit);
    String pom = read("pom.xml");
    result.put(
        "pom.xml",
        new SourceUnit(
            "pom.xml",
            "pom.xml",
            1,
            (int) pom.lines().count(),
            pom,
            "Maven build and dependencies",
            ""));
    index = Map.copyOf(result);
    return index;
  }

  private String read(String path) {
    try {
      return new ClassPathResource("META-INF/devintel/" + path)
          .getContentAsString(StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new Problem(
          "Build references are missing. Rebuild DevIntel with Maven to restore them.");
    }
  }

  private static class Explanation {
    final Map<String, SourceUnit> index;
    final List<SourceUnit> refs = new ArrayList<>();
    final StringBuilder text = new StringBuilder("About DevIntel • Build guide\n");

    Explanation(Map<String, SourceUnit> index) {
      this.index = index;
    }

    void source() {
      add(
          "For an imported project, the JDK compiler API parses Java files without running them."
              + " Spring Data JPA replaces the active source index in a transaction.",
          "JavaAnalyzer.parse",
          "SourceServiceImpl.index",
          "SourceRepository");
    }

    void ai(String model) {
      add(
          "For code questions, DevIntel ranks relevant excerpts and uses Spring AI with local"
              + " Ollama for explanations. The configured chat model is "
              + model
              + ". Model interpretations can be wrong. Expand the references to check them.",
          "EvidenceSearch.find",
          "LocalModel.ask");
    }

    void add(String sentence, String... symbols) {
      text.append("\n").append(sentence);
      for (String symbol : symbols) {
        var ref = index.get(symbol);
        if (ref == null)
          throw new Problem(
              "This build lacks evidence for "
                  + symbol
                  + ". Check the source before relying on this answer.");
        if (!refs.contains(ref)) refs.add(ref);
        text.append(" [").append(refs.indexOf(ref) + 1).append("]");
      }
      text.append("\n");
    }

    ChatReply reply() {
      if (refs.isEmpty())
        text.append(
            "I can't verify that from this build. Ask about DevIntel’s architecture, source"
                + " indexing, model, SQL safeguards or incident monitoring.");
      return new ChatReply(text.toString(), List.copyOf(refs), null, "", List.of(), List.of());
    }
  }
}
