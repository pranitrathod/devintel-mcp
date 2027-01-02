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

  static List<String> calls(SourceUnit unit) {
    return members(unit, CALLS);
  }

  static List<String> contracts(SourceUnit unit) {
    return members(unit, CONTRACTS);
  }

  public static boolean directlyCalls(SourceUnit unit, String name) {
    return members(unit, CALLS).contains(name);
  }

  private static final Pattern HEADER =
      Pattern.compile(
          "@RequestHeader\\s*\\(\\s*(?:(?:name|value)\\s*=\\s*)?\"([^\"]+)\"[^)]*\\)\\s+(?:final\\s+)?[\\w.]+\\s+(\\w+)");

  /** Trace a named Spring header only when the same argument is visible at each step. */
  public static String header(String question, List<SourceUnit> path) {
    var entry = path.getFirst();
    var match = HEADER.matcher(entry.body);
    while (match.find()) {
      String header = match.group(1), parameter = match.group(2);
      if (!question.toLowerCase(Locale.ROOT).contains(header.toLowerCase(Locale.ROOT))) continue;
      var answer =
          new StringBuilder(
              "The `"
                  + header
                  + "` header supplies `"
                  + parameter
                  + "` to `"
                  + entry.symbol
                  + "`. [1]");
      for (int i = 1; i < path.size(); i++) {
        var candidate = path.get(i);
        if (!calls(entry).contains(candidate.symbol)
            && Collections.disjoint(calls(entry), contracts(candidate))) continue;
        String name = candidate.symbol.split("[.]")[1];
        var forwarded =
            Pattern.compile("\\b" + Pattern.quote(name) + "\\s*\\(([^()]*)\\)")
                .matcher(entry.body.substring(match.end()));
        var signature =
            Pattern.compile("\\b" + Pattern.quote(name) + "\\s*\\(([^()]*)\\)\\s*\\{")
                .matcher(candidate.body);
        if (!forwarded.find() || !signature.find()) continue;
        var args = Arrays.stream(forwarded.group(1).split(",")).map(String::strip).toList();
        var params = signature.group(1).split(",");
        int pos = args.indexOf(parameter);
        if (pos < 0
            || params.length != args.size()
            || !params[pos].strip().endsWith(" " + parameter)) continue;
        String body = candidate.body.substring(signature.end());
        var event =
            Pattern.compile(
                    "\\bpublish\\s*\\(\\s*\"([A-Z0-9_]+)\"[^;()]*\\b"
                        + Pattern.quote(parameter)
                        + "\\b[^;()]*\\)")
                .matcher(body);
        if (event.find()) {
          answer.append(" In `").append(candidate.symbol).append("`, ");
          if (parameter.equals("actorId"))
            answer.append("it identifies who performed the action for the ");
          else answer.append("it is passed to the ");
          answer.append("`").append(event.group(1)).append("` event. [").append(i + 1).append("]");
          var role = Pattern.compile("\\b(\\w+)\\.getRole\\(\\)").matcher(body);
          if (role.find() && !role.group(1).equals(parameter))
            answer
                .append(" The role check here applies to `")
                .append(role.group(1))
                .append("`. [")
                .append(i + 1)
                .append("]");
          return answer.toString();
        }
      }
    }
    return "";
  }

  public static String describe(List<SourceUnit> path, String processing) {
    var entry = path.getFirst();
    var details = Pattern.compile(" returns (.+?) parameters \\[([^]]*)]").matcher(entry.facts);
    String input = "`" + entry.symbol + "`";
    String outcome = "";
    if (details.find()) {
      if (!details.group(2).isBlank()) input += " takes " + details.group(2);
      outcome =
          details.group(1).equals("void")
              ? "The handler declares no return value. [1]"
              : "The handler returns `" + details.group(1) + "`. [1]";
    }
    var status =
        Pattern.compile("ResponseEntity\\.status\\(HttpStatus\\.(\\w+)\\)").matcher(entry.body);
    if (status.find()) outcome += " The response uses `" + status.group(1) + "`. [1]";
    for (int i = 0; i < path.size(); i++) {
      var event = Pattern.compile("\\bpublish\\(\\s*\"([A-Z0-9_]+)\"").matcher(path.get(i).body);
      if (event.find()) {
        outcome +=
            " The code includes a call to publish `" + event.group(1) + "`. [" + (i + 1) + "]";
        break;
      }
    }
    return "**Input** · "
        + input
        + ". [1]\n**Processing** · "
        + processing
        + (outcome.isBlank() ? "" : "\n**Outcome** · " + outcome.strip());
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
