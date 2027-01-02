package devintel.util;

import devintel.entity.SourceUnit;
import java.util.*;
import java.util.regex.Pattern;

/** Follow outgoing calls only. An interface implementation is a candidate, never runtime proof. */
public final class RequestFlow {
  private final Map<String, List<SourceUnit>> methods = new HashMap<>();
  private final Map<String, List<SourceUnit>> implementations = new HashMap<>();
  private final List<SourceUnit> endpoints;
  private static final Pattern FLOW =
      Pattern.compile(
          "(?i)\\b(explain|flow|walkthrough|walk me through|end.to.end|step by step|what"
              + " happens|trace|journey|lifecycle|creation|workflow|how (?:is|does|do)|request"
              + " header|x-[a-z-]+)\\b");

  public RequestFlow(List<SourceUnit> source, List<SourceUnit> endpoints) {
    this.endpoints = endpoints;
    for (var unit : source) {
      if (!unit.symbol.contains(".")) continue;
      methods.computeIfAbsent(unit.symbol, k -> new ArrayList<>()).add(unit);
      for (String contract : SourceFlow.contracts(unit))
        implementations.computeIfAbsent(contract, k -> new ArrayList<>()).add(unit);
    }
  }

  public static boolean requested(String q) {
    return FLOW.matcher(q).find()
        && !q.matches(
            "(?is).*\\b(who"
                + " calls|callers|duplicate\\w*|retry|retries|idempoten\\w*|tables?|impact)\\b.*");
  }

  private static Set<String> terms(String text) {
    var words =
        new HashSet<>(
            Arrays.asList(
                text.replaceAll("([a-z])([A-Z])", "$1 $2")
                    .toLowerCase(Locale.ROOT)
                    .replaceAll("\\b(creation|creating|created)\\b", "create")
                    .replaceAll("\\b(assignment|assigning|assigned)\\b", "assign")
                    .replaceAll("\\b(submitting|submitted|submission)\\b", "submit")
                    .replaceAll("\\b(updating|updated)\\b", "update")
                    .split("[^a-z0-9]+")));
    words.removeIf(
        w ->
            w.length() < 3
                || Set.of(
                        "controller",
                        "api",
                        "service",
                        "request",
                        "the",
                        "this",
                        "for",
                        "and",
                        "how")
                    .contains(w));
    for (var w : List.copyOf(words))
      if (w.length() > 4 && w.endsWith("s")) words.add(w.substring(0, w.length() - 1));
    return words;
  }

  public List<SourceUnit> find(String question, SourceUnit suggested) {
    if (!requested(question)) return List.of();
    String q = question.toLowerCase(Locale.ROOT);
    var keywords = terms(question);
    boolean explicit = q.matches("(?s).*\\b[a-z]\\w*\\.[a-z]\\w*\\b.*");
    boolean general =
        q.matches(
            "(?s).*(?:project|application|app|repo|codebase|main|typical|this|its) (?:request"
                + " )?(?:flow|workflow|journey)[?.! ]*");
    int best = 0;
    SourceUnit entry = null;
    for (var endpoint : endpoints) {
      var parts = endpoint.symbol.split("[.]", 2);
      var domain = terms(parts[0]);
      boolean matchesWholeDomain = keywords.containsAll(domain);
      domain.retainAll(keywords);
      var action = terms(parts[1]);
      action.removeAll(domain);
      action.retainAll(keywords);
      int score = 0;
      if (Pattern.compile("(?i)\\b" + Pattern.quote(endpoint.symbol) + "\\b").matcher(q).find())
        score = 100;
      else if (!explicit && !domain.isEmpty() && !action.isEmpty())
        // "Order creation" fits OrderController more closely than BulkOrderController.
        score =
            10 * (domain.size() + action.size())
                - terms(parts[1]).size()
                + (matchesWholeDomain ? 1 : 0);
      else if (general && suggested == endpoint) score = 1;
      if (score > best) {
        entry = endpoint;
        best = score;
      } else if (score == best && score > 0) entry = null;
    }
    if (entry == null) return List.of();
    var path = new LinkedHashSet<SourceUnit>();
    visit(entry, path, 0);
    return List.copyOf(path);
  }

  private void visit(SourceUnit unit, Set<SourceUnit> path, int depth) {
    if (depth > 4 || path.size() >= 10 || !path.add(unit)) return;
    var next = new ArrayList<SourceUnit>();
    for (String call : SourceFlow.calls(unit)) {
      var targets = methods.getOrDefault(call, List.of());
      if (targets.size() != 1) continue;
      var target = targets.getFirst();
      next.add(target);
      var overrides = implementations.getOrDefault(call, List.of());
      if (overrides.size() == 1) next.add(overrides.getFirst());
    }
    // Follow business services before helpers, getters and response converters.
    next.sort(
        Comparator.comparing(
            u -> !u.symbol.matches(".*(?:Service|ServiceImpl|Handler|UseCase|Creator)\\..*")));
    for (var method : next) visit(method, path, depth + 1);
  }
}
