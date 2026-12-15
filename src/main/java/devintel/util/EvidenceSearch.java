package devintel.util;

import devintel.entity.SourceUnit;
import devintel.exception.Problem;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.*;
import org.springframework.stereotype.Component;

@Component
public class EvidenceSearch {
  private static final Set<String> IGNORED =
      Set.of(
          "the",
          "for",
          "simple",
          "words",
          "terms",
          "plain",
          "english",
          "are",
          "and",
          "sql",
          "usedby",
          "this",
          "what",
          "which",
          "where",
          "when",
          "used",
          "uses",
          "service",
          "method",
          "methods",
          "that",
          "does",
          "from",
          "into",
          "please",
          "give",
          "show",
          "explain",
          "complete",
          "project",
          "architecture",
          "flow",
          "table",
          "tables",
          "class",
          "business",
          "logic",
          "apis",
          "database",
          "calls",
          "call",
          "modify",
          "impact",
          "change",
          "happens",
          "would",
          "source",
          "code");

  // A method with the same name on a different class is not evidence for an explicit symbol.
  private static final Pattern SYMBOL =
      Pattern.compile(
          "\\b[A-Z][A-Za-z0-9_$]*(?:\\.[a-z][A-Za-z0-9_$]*|[a-z](?:Controller|Service|Repository|Dao|ServiceImpl))\\b");

  public static void verifySymbols(List<SourceUnit> units, String question) {
    var names = SYMBOL.matcher(question);
    while (names.find()) {
      String requested = names.group().replaceFirst("\\.java$", "");
      if (units.stream().noneMatch(u -> u.symbol.equals(requested)))
        throw new Problem(
            "No matching declaration for "
                + requested
                + " in the active Java index. Check spelling and the imported project.");
    }
  }

  public List<SourceUnit> find(List<SourceUnit> units, String question, float[] vector) {
    verifySymbols(units, question);
    String normalized = normalize(question);
    boolean retry = normalized.matches("(?s).*\\b(duplicates?|retry|idempotency|idempotent)\\b.*");
    var terms =
        Arrays.stream(normalized.split("[^a-z0-9_]+"))
            .filter(t -> t.length() > 2 && !IGNORED.contains(t))
            .distinct()
            .toList();
    var identifiers =
        new HashSet<>(Arrays.asList(normalized.replaceAll("[.]+$", "").split("[^a-z0-9_$.]+")));
    // A domain word like "ticket" in "ticket creation" is not an explicit class request.
    identifiers.removeIf(
        word ->
            !word.matches(
                ".*(controller|repository|service|serviceimpl|dao|client|handler|manager|processor|factory|mapper|validator)$"));
    var bySymbol = new HashMap<String, List<SourceUnit>>();
    var ranks = new HashMap<SourceUnit, Double>();
    boolean tableQuestion = question.toLowerCase(Locale.ROOT).contains("table");
    for (var u : units) {
      bySymbol.computeIfAbsent(u.symbol, x -> new ArrayList<>()).add(u);
      String symbol = normalize(u.symbol), facts = normalize(u.facts), body = normalize(u.body);
      double score = 0;
      for (String term : terms) {
        if (symbol.contains(term)) score += 12;
        else if (body.contains(term) && facts.contains(term)) score += 9;
        else if (facts.contains(term)) score += 6;
        else if (body.contains(term)) score += 4;
      }
      if (retry
          && u.symbol.contains(".")
          && (body.contains("idempotenc") || body.contains("request_key"))) score += 18;
      if (retry && body.contains("idempotenc") && body.contains("conflict")) score += 8;
      if (terms.isEmpty()) {
        if (tableQuestion)
          score =
              facts.contains("sql/jpql candidate") || body.matches("(?s).*(@table|@query).*")
                  ? 10
                  : 0;
        else if (!u.symbol.contains(".")) score = facts.contains("@") ? 5 : 1;
      }
      if (!terms.isEmpty() && vector != null && u.embedding != null)
        score += 5 * Math.max(0, similarity(vector, u.embedding) - 0.3);
      if (u.path.contains("src/test/") && !question.toLowerCase(Locale.ROOT).contains("test"))
        score *= 0.15;
      if (normalized.contains(symbol) && u.symbol.contains(".")) score += 35;
      if (identifiers.contains(symbol) && !symbol.contains(".") && symbol.length() > 3) score += 40;
      ranks.put(u, score);
    }
    Comparator<SourceUnit> best =
        Comparator.<SourceUnit>comparingDouble(ranks::get)
            .reversed()
            .thenComparing(SourceUnit::citation);
    List<SourceUnit> seeds =
        units.stream()
            .filter(u -> ranks.get(u) > 0)
            .sorted(best)
            .limit(terms.isEmpty() ? 12 : 3)
            .toList();
    if (seeds.isEmpty())
      throw new Problem(
          "No matching source evidence. Check spelling or index a different project.");
    // Keep method calls separate from class membership. Otherwise every sibling method becomes a
    // caller.
    Map<SourceUnit, Set<SourceUnit>> graph = new HashMap<>();
    for (var u : units) {
      for (String link : u.links.split(" ")) {
        var targets = bySymbol.get(link);
        if (targets == null && link.contains(".")) targets = bySymbol.get(link.split("\\.")[0]);
        connect(graph, u, targets);
      }
    }
    // Prefer direct callers and callees to unrelated methods such as other controllers' create().
    var exact =
        seeds.stream()
            .filter(u -> u.symbol.contains(".") && normalized.contains(normalize(u.symbol)))
            .toList();
    if (!exact.isEmpty()) seeds = exact;
    var found = new LinkedHashSet<>(seeds);
    var first = seeds.getFirst();
    if (!first.symbol.contains(".") && identifiers.contains(normalize(first.symbol))) {
      found.clear();
      found.add(first);
      units.stream()
          .filter(
              u ->
                  u.path.equals(first.path)
                      && u.symbol.startsWith(first.symbol + ".")
                      && !u.symbol.endsWith(".<init>"))
          .sorted(best)
          .limit(7)
          .forEach(found::add);
      found.addAll(seeds);
    }
    var queue = new ArrayDeque<>(seeds);
    while (!queue.isEmpty() && found.size() < 18) {
      var current = queue.remove();
      var neighbors = new LinkedHashSet<>(graph.getOrDefault(current, Set.of()));
      if (current.symbol.contains("."))
        neighbors.addAll(bySymbol.getOrDefault(current.symbol.split("\\.")[0], List.of()));
      else if (seeds.contains(current))
        units.stream()
            .filter(u -> u.symbol.startsWith(current.symbol + "."))
            .limit(8)
            .forEach(neighbors::add);
      for (var next : neighbors.stream().sorted(best).toList())
        if (found.size() < 18 && found.add(next)) queue.add(next);
    }
    return List.copyOf(found);
  }

  private static void connect(
      Map<SourceUnit, Set<SourceUnit>> graph, SourceUnit source, List<SourceUnit> targets) {
    if (targets == null) return;
    for (var t : targets) {
      graph.computeIfAbsent(source, k -> new LinkedHashSet<>()).add(t);
      graph.computeIfAbsent(t, k -> new LinkedHashSet<>()).add(source);
    }
  }

  private String normalize(String s) {
    return s.toLowerCase(Locale.ROOT).replace("creation", "create");
  }

  private double similarity(float[] query, String stored) {
    String[] values = stored.substring(1, stored.length() - 1).split(", ");
    if (query.length != values.length) return 0;
    double dot = 0, a = 0, b = 0;
    for (int i = 0; i < values.length; i++) {
      double v = Double.parseDouble(values[i]);
      dot += query[i] * v;
      a += query[i] * query[i];
      b += v * v;
    }
    return dot / Math.sqrt(Math.max(1e-10, a * b));
  }
}
