package devintel.util;

import devintel.entity.SourceUnit;
import java.util.*;

/** Select an evidence source before contacting the model. Only the project path can invoke SQL. */
public enum ChatRoute {
  GENERAL,
  WEATHER,
  INCIDENT,
  PROJECT;

  public static ChatRoute choose(String question, List<SourceUnit> units, boolean followUp) {
    String q = question.toLowerCase(Locale.ROOT).strip();
    if (q.startsWith("general:")) return GENERAL;
    if (q.startsWith("code:")
        || ChatIntent.asksAbout(q, "(?:this|my|our|the) (?:app|application|code base)"))
      return PROJECT;
    if (q.matches(
            "(?s)^(?:please )?(?:show|explain|trace|describe|who calls|what does|how does|where is)"
                + " .*\\b[a-z]\\w*\\.[a-z]\\w*.*")
        || q.matches("(?s)^(?:explain )?(?:select|with) .*\\bfrom\\b.*")) return PROJECT;
    if (q.matches(
        "(?s).*\\b(which (service|check)s? (is|are) (healthy|up|running|failing)|failed"
            + " checks?|checks failed|service status)\\b.*")) return INCIDENT;
    if (q.matches("(?s).*(payment|inventory|catalog) (up|down|healthy|running|failing)\\b.*"))
      return INCIDENT;
    if (q.matches(
        "(?s)^(?:get|show|fetch|retrieve|give|find) (?:me )?(?:[a-z]+ (?:details for )?id |asset"
            + " )\\d+[?.! ]*")) return PROJECT;
    if (q.matches(
        "(?s).*\\b(project|repo|codebase|source"
            + " code|repository|controller|\\w+(controller|dao|repository|service))\\b.*"))
      return PROJECT;
    if (q.matches("(?s).*\\b(weather|temperature outside)\\b.*")
        && !q.matches("(?s).*\\b(project|code|class|method|api|table|controller|service)\\b.*"))
      return WEATHER;
    if (q.matches(
            "(?s).*\\b(incidents?|rca|root cause|service health|service logs?|what failed|what went"
                + " wrong|which services? (are up|is down)|status of (the )?services|failed"
                + " services?|(?:failure|error|failed) logs?|which services? (failed|are"
                + " down)|services? (down|status)|(?:demo|synthetic|http) checks?)\\b.*")
        || q.matches(
            "(?s).*(payment|inventory|catalog|service).*(fail|down|recover|healthy|logs?).*")
        || q.matches("(?s).*(fail|down|fix|logs?).*(payment|inventory|catalog|services?).*"))
      return INCIDENT;
    if (q.matches(
            "(?s).*\\b(project|repo|repository|codebase|source|controller|endpoints?|tables?|columns?|records?|rows?|schema|dao|apis?|joins?|[a-z]+_\\w+|\\w+(controller|dao|repository|service))\\b.*")
        || q.matches(
            "(?s).*\\b(this|our|my|the)"
                + " (app|application|service|method|class|flow|architecture|database)\\b.*")
        || (followUp && q.matches("(?s).*\\b(it|its|their|them|his|her)\\b.*"))) return PROJECT;
    if (q.matches(
        "(?s).*\\b(order creation|business logic|execution flow|callers?|methods?|this class|java"
            + " files?|sql executed|code changes?)\\b.*")) return PROJECT;
    if (q.matches("(?s).*\\b(data (from|of)|how does it work|show logs|show me the logs)\\b.*"))
      return q.contains("logs") ? INCIDENT : PROJECT;
    if (!units.isEmpty()
        && q.matches(
            "(?s).*\\b(flow|workflow|walkthrough|trace|creation|assignment|x-[a-z-]+)\\b.*"))
      return PROJECT;
    var words = new HashSet<>(Arrays.asList(q.split("[^a-z0-9_]+")));
    if (q.matches("(?s).*\\b(duplicate|prevent|created?|retry|explain|trace)\\b.*"))
      for (String word : List.copyOf(words))
        if (word.length() > 4 && word.endsWith("s"))
          words.add(word.substring(0, word.length() - 1));
    for (var unit : units) {
      String symbol = unit.symbol.toLowerCase(Locale.ROOT);
      String owner = symbol.split("\\.", 2)[0];
      if (words.contains(owner)
          || (owner.endsWith("application")
              && words.contains(owner.substring(0, owner.length() - 11)))
          || (symbol.contains(".") && q.contains(symbol))) return PROJECT;
    }
    return GENERAL;
  }
}
