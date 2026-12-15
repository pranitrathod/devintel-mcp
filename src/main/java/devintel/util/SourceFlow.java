package devintel.util;

import devintel.entity.SourceUnit;
import java.util.*;
import java.util.regex.Pattern;

/** Calls and possible interface implementations are separate observations in JavaAnalyzer. */
public final class SourceFlow {
  private static final Pattern CALLS = Pattern.compile(" calls \\[([^\\]]*)]");
  private static final Pattern CONTRACTS = Pattern.compile(" possible contracts \\[([^\\]]*)]");

  private SourceFlow() {}

  private static List<String> members(SourceUnit unit, Pattern pattern) {
    var match = pattern.matcher(unit.facts);
    if (!match.find() || match.group(1).isBlank()) return List.of();
    return Arrays.asList(match.group(1).split(", "));
  }

  public static boolean directlyCalls(SourceUnit unit, String name) {
    return members(unit, CALLS).contains(name);
  }

  public static String fallback(List<SourceUnit> evidence) {
    var first = evidence.getFirst();
    if (first.body.matches("(?s).*@\\w*Mapping\\b.*")) {
      String trace = controller(evidence);
      if (!trace.isEmpty()) return trace;
    }
    var calls = members(first, CALLS).stream().distinct().limit(4).toList();
    if (!calls.isEmpty())
      return "From the code, `" + first.symbol + "` calls " + String.join(", ", calls) + ". [1]";
    var methods = new ArrayList<String>();
    for (int i = 1; i < evidence.size(); i++) {
      var unit = evidence.get(i);
      if (unit.path.equals(first.path) && unit.symbol.startsWith(first.symbol + "."))
        methods.add(unit.symbol + " [" + (i + 1) + "]");
    }
    if (!methods.isEmpty())
      return "`" + first.symbol + "` [1] defines " + String.join(", ", methods) + ".";
    return "I found `"
        + first.symbol
        + "` [1], but the retrieved code doesn't establish the answer. Try naming a specific method"
        + " or API.";
  }

  public static String controller(List<SourceUnit> evidence) {
    var entry = evidence.getFirst();
    var mapping =
        entry.body.lines().filter(line -> line.contains("Mapping")).findFirst().orElse("").strip();
    var steps = new ArrayList<String>();
    for (var called : members(entry, CALLS)) {
      for (int i = 1; i < evidence.size(); i++) {
        var method = evidence.get(i);
        if (!called.equals(method.symbol)) continue;
        steps.add(entry.symbol + " calls " + called + " [" + (i + 1) + "].");
        addOperations(steps, method, i);
        for (int j = 1; j < evidence.size(); j++) {
          var candidate = evidence.get(j);
          if (!members(candidate, CONTRACTS).contains(called)) continue;
          steps.add("Possible implementation · " + candidate.symbol + " [" + (j + 1) + "].");
          addOperations(steps, candidate, j);
        }
      }
    }
    if (steps.isEmpty()) return "";
    return mapping
        + " [1]\n"
        + String.join("\n", steps)
        + "\n"
        + "Static links only. Check the active profile and conditions before assuming a write"
        + " occurred.";
  }

  private static void addOperations(List<String> steps, SourceUnit method, int index) {
    var persistence =
        members(method, CALLS).stream()
            .filter(call -> call.matches(".*(?:Repository|Dao|JdbcTemplate)\\.\\w+"))
            .distinct()
            .limit(4)
            .toList();
    if (!persistence.isEmpty())
      steps.add(
          "Data access calls in "
              + method.symbol
              + " ["
              + (index + 1)
              + "] · "
              + String.join(", ", persistence));
  }
}
