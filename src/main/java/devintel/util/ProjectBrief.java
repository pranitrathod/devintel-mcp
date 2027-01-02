package devintel.util;

import devintel.entity.SourceUnit;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Describe capabilities from declarations. Never infer a sequence from method order. */
final class ProjectBrief {
  private final List<SourceUnit> refs = new ArrayList<>();

  private String cite(SourceUnit unit) {
    if (!refs.contains(unit)) refs.add(unit);
    return " [" + (refs.indexOf(unit) + 1) + "]";
  }

  private static String words(String name) {
    return name.replaceAll("(?<=[a-z0-9])(?=[A-Z])", " ")
        .replace('_', ' ')
        .toLowerCase(Locale.ROOT);
  }

  private static String owner(SourceUnit method) {
    return method.symbol.split("[.]")[0];
  }

  private static final Pattern REQUEST =
      Pattern.compile("\\b(?:Create|Add|Register)([A-Z]\\w*?)Request\\b");

  private static String resource(SourceUnit method, String topic) {
    var request = REQUEST.matcher(method.body);
    if (request.find()) return words(request.group(1));
    return topic;
  }

  private static String action(SourceUnit method, String topic) {
    String verb = words(method.symbol.substring(method.symbol.indexOf('.') + 1));
    return switch (verb) {
      case "create", "add", "register" ->
          verb + " " + article(resource(method, topic)) + resource(method, topic);

      case "assign" -> "assign it";
      case "comment" -> "add a comment";
      case "status" ->
          method.body.matches("(?s).*@(Patch|Put|Post)Mapping.*") ? "change its status" : "";
      case "update", "cancel", "approve", "close", "resolve", "reject", "delete" -> verb + " it";
      case "find", "list", "comments" -> "";
      default ->
          verb.matches(
                  "(create|submit|add|assign|update|change|cancel|find|send|calculate|search|process|generate|save|validate|publish|read|write|parse|convert|list|approve|reject|close|open|book|check|track|manage|register|upload|download|analyze)"
                      + " .+")
              ? verb
              : "";
    };
  }

  private static String article(String word) {
    return word.matches("[aeiou].*") ? "an " : "a ";
  }

  ProjectContext.Overview describe(
      List<SourceUnit> source, List<SourceUnit> endpoints, SourceUnit ownerClass) {
    var candidates =
        endpoints.isEmpty()
            ? source.stream()
                .filter(
                    u ->
                        u.symbol.contains(".")
                            && !u.symbol.contains("<")
                            && !u.body.matches("(?s).*\\bprivate\\b.*"))
                .toList()
            : endpoints;
    // Keep identically named classes in separate modules apart.
    var groups =
        candidates.stream()
            .collect(
                Collectors.groupingBy(
                    u -> u.path + "#" + owner(u), TreeMap::new, Collectors.toList()));
    var examples =
        groups.values().stream()
            .sorted(
                Comparator.<List<SourceUnit>>comparingInt(List::size)
                    .reversed()
                    .thenComparing(group -> !topic(group).equals(resourceTopic(group))))
            .toList();
    var apps =
        source.stream()
            .filter(u -> !u.symbol.contains(".") && u.body.contains("@SpringBootApplication"))
            .sorted(Comparator.comparing(u -> u.path))
            .toList();
    String title = "This project";
    if (ownerClass != null) title = ownerClass.symbol + cite(ownerClass);
    else if (!apps.isEmpty()) {
      var app = apps.getFirst();
      String name = app.symbol.replaceFirst("(Application|App)$", "");
      title = (name.isEmpty() ? "This Spring Boot project" : name) + cite(app);
    }
    var text = new StringBuilder("Project in brief\n");
    boolean needsExplanation = false;
    if (examples.isEmpty()) {
      text.append(title)
          .append(" declares ")
          .append(String.join(", ", source.stream().limit(3).map(u -> u.symbol + cite(u)).toList()))
          .append(". I couldn't identify a user workflow from these declarations.");
    } else {
      var main = examples.getFirst();
      String topic = resourceTopic(main);
      var actions = new LinkedHashMap<String, SourceUnit>();
      for (var method : main.stream().sorted(Comparator.comparingInt(u -> u.firstLine)).toList()) {
        String action = action(method, topic);
        if (!action.isEmpty()
            && !(actions.isEmpty() && (action.endsWith(" it") || action.contains(" its "))))
          actions.putIfAbsent(action, method);
      }
      var phrases =
          actions.entrySet().stream().limit(4).map(e -> e.getKey() + cite(e.getValue())).toList();
      if (!phrases.isEmpty()) {
        text.append(title).append(endpoints.isEmpty() ? " includes methods to " : " lets you ");
        for (int i = 0; i < phrases.size(); i++) {
          if (i > 0) text.append(i == phrases.size() - 1 ? (i == 1 ? " and " : ", and ") : ", ");
          text.append(phrases.get(i));
        }
        text.append(".");
      } else {
        needsExplanation = true;
        text.append(title)
            .append(
                endpoints.isEmpty()
                    ? " includes Java methods for "
                    : " exposes web operations for ")
            .append(topic)
            .append(". Examples include ")
            .append(
                String.join(
                    ", ", main.stream().limit(3).map(u -> "`" + u.symbol + "`" + cite(u)).toList()))
            .append(".");
      }
      var other = new LinkedHashMap<String, SourceUnit>();
      for (var group : examples.stream().skip(1).toList()) {
        if (resourceTopic(group).equals(topic)) continue;
        for (var method : group) {
          var match = REQUEST.matcher(method.body);
          if (method.symbol.endsWith(".create") && match.find()) {
            String noun = words(match.group(1));
            if (!noun.equals(topic)) other.putIfAbsent("create " + article(noun) + noun, method);
          }
        }
      }
      if (!other.isEmpty())
        text.append("\nYou can also ")
            .append(
                String.join(
                    " and ",
                    other.entrySet().stream()
                        .limit(2)
                        .map(e -> e.getKey() + cite(e.getValue()))
                        .toList()))
            .append(".");
      if (apps.size() > 1)
        text.append(
                "\nI found multiple Spring Boot entry points. These features may run separately.")
            .append(cite(apps.get(1)));
    }
    return new ProjectContext.Overview(text.toString(), List.copyOf(refs), needsExplanation);
  }

  private static String resourceTopic(List<SourceUnit> group) {
    String name = topic(group);
    return group.stream()
        .filter(u -> u.symbol.endsWith(".create"))
        .findFirst()
        .map(u -> resource(u, name))
        .orElse(name);
  }

  private static String topic(List<SourceUnit> group) {
    String name = owner(group.getFirst());
    String domain =
        name.replaceFirst("(RestController|Controller|ServiceImpl|Service|Repository|Impl)$", "");
    return words(domain.isEmpty() ? name : domain);
  }
}
