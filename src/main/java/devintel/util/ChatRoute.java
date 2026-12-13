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
        || q.matches(
            "(?s).*\\b(project|repo|codebase|source"
                + " code|repository|controller|\\w+(controller|dao|repository|service))\\b.*"))
      return PROJECT;
    if (q.matches("(?s).*\\b(weather|temperature outside)\\b.*")
        && !q.matches("(?s).*\\b(project|code|class|method|api|table|controller|service)\\b.*"))
      return WEATHER;
    if (q.matches(
            "(?s).*\\b(incidents?|rca|root cause|service health|service logs?|what failed|what went"
                + " wrong|which services? (are up|is down)|status of (the )?services|failed"
                + " services?|failure logs?|which services? (failed|are down)|services?"
                + " (down|status)|demo checks?)\\b.*")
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
            + " files?|sql executed|code changes?)\\b.*"))
      return PROJECT;
    if (q.matches("(?s).*\\b(data (from|of)|how does it work|show logs|show me the logs)\\b.*"))
      return q.contains("logs") ? INCIDENT : PROJECT;
    var words = new HashSet<>(Arrays.asList(q.split("[^a-z0-9_]+")));
    for (var unit : units) {
      String symbol = unit.symbol.toLowerCase(Locale.ROOT);
      if (words.contains(symbol.split("\\.")[0]) || (symbol.contains(".") && q.contains(symbol)))
        return PROJECT;
    }
    return GENERAL;
  }
}
