package devintel.util;

import devintel.entity.SourceUnit;
import java.util.*;
import java.util.regex.Pattern;

/** One read of the current source index. Table names are evidence, never authorization. */
public final class ProjectContext {
  private static final Pattern MAPPING =
      Pattern.compile(
          "@(?:[\\w.]+\\.)?(?:Table|JoinTable)\\s*\\([^)]*?\\bname\\s*=\\s*\"([a-zA-Z_][a-zA-Z_0-9]*)\"");
  private static final Pattern SQL =
      Pattern.compile(
          "(?i)SQL/JPQL candidate (?:from|join|update|insert into|delete from) (?:\\w+\\.)?(\\w+)");
  private final List<SourceUnit> source;
  private final RequestFlow flows;
  public final TextSources documents;
  private final Map<String, SourceUnit> mappings = new LinkedHashMap<>();
  public final long revision;

  public ProjectContext(List<SourceUnit> units) {
    revision = units.stream().mapToLong(u -> u.id == null ? 0 : u.id).max().orElse(0);
    documents = new TextSources(units);
    var javaUnits = units.stream().filter(u -> !u.textSource()).toList();
    var production = javaUnits.stream().filter(u -> !u.path.contains("src/test/")).toList();
    source = production.isEmpty() ? javaUnits : production;
    flows = new RequestFlow(source, endpoints());
    for (var u : source) {
      var match = MAPPING.matcher(u.body);
      while (match.find()) mappings.putIfAbsent(match.group(1).toLowerCase(Locale.ROOT), u);
    }
    for (var u : source) {
      if (u.body.matches("(?s).*@(?:[\\w.]+\\.)?Query\\b.*")
          && !u.body.matches("(?s).*nativeQuery\\s*=\\s*true.*")) continue;
      var match = SQL.matcher(u.facts.split("\\nDecision trace\\n", 2)[0]);
      while (match.find()) mappings.putIfAbsent(match.group(1).toLowerCase(Locale.ROOT), u);
    }
  }

  public boolean hasJava() {
    return !source.isEmpty();
  }

  public boolean namedOverview(String question) {
    var names =
        source.stream()
            .filter(u -> u.body.contains("@SpringBootApplication"))
            .map(u -> u.symbol.replaceFirst("(Application|App)$", ""))
            .filter(n -> n.length() >= 3)
            .toList();
    return mentioned(question, names).stream()
        .anyMatch(name -> ChatIntent.asksAbout(question, Pattern.quote(name) + "(?: project)?"));
  }

  public List<SourceUnit> flow(String question) {
    if (source.isEmpty() || !RequestFlow.requested(question)) return List.of();
    var example =
        brief().evidence().stream().filter(u -> u.symbol.contains(".")).findFirst().orElse(null);
    return flows.find(question, example);
  }

  public Overview brief() {
    return new ProjectBrief().describe(source, endpoints(), null);
  }

  public Optional<Overview> classBrief(String question) {
    var names =
        new HashSet<>(Arrays.asList(question.toLowerCase(Locale.ROOT).split("[^a-z0-9_$]+")));
    var classes =
        source.stream()
            .filter(
                u ->
                    !u.symbol.contains(".")
                        && names.contains(u.symbol.toLowerCase(Locale.ROOT))
                        && asksAboutClass(question, u.symbol))
            .toList();
    if (classes.size() != 1) return Optional.empty();
    var type = classes.getFirst();
    var methods =
        endpoints().stream()
            .filter(u -> u.path.equals(type.path) && u.symbol.startsWith(type.symbol + "."))
            .toList();
    if (methods.isEmpty()) return Optional.empty();
    return Optional.of(new ProjectBrief().describe(methods, methods, type));
  }

  private boolean asksAboutClass(String question, String symbol) {
    return ChatIntent.asksAbout(
        question.replaceFirst("(?i) for (?:a |the )?user[?.! ]*$", ""),
        "(?:the )?" + Pattern.quote(symbol));
  }

  public List<SourceUnit> endpoints() {
    return source.stream()
        .filter(
            u ->
                u.symbol.contains(".")
                    && u.body.matches("(?s).*@(?:Get|Post|Put|Delete|Patch|Request)Mapping\\b.*"))
        .toList();
  }

  public Set<String> tables() {
    return mappings.keySet();
  }

  public List<SourceUnit> references(Collection<String> names) {
    return names.stream()
        .map(n -> mappings.get(n.toLowerCase(Locale.ROOT)))
        .filter(Objects::nonNull)
        .distinct()
        .toList();
  }

  public List<String> mentioned(String question, Collection<String> candidates) {
    return candidates.stream()
        .filter(
            name ->
                Pattern.compile("(?i)\\b" + Pattern.quote(name) + "\\b").matcher(question).find())
        .toList();
  }

  public record Overview(String text, List<SourceUnit> evidence, boolean needsExplanation) {}

  /** Derive each role directly from the declaration and cite representative classes. */
  public Overview overview() {
    var refs = new ArrayList<SourceUnit>();
    var text = new StringBuilder("Static project overview\n");
    var classes =
        source.stream()
            .filter(u -> !u.symbol.contains("."))
            .sorted(Comparator.comparing(u -> u.symbol))
            .toList();
    role(text, refs, classes, "Spring Boot entry point", "@SpringBootApplication\\b");
    role(text, refs, classes, "HTTP controllers", "@(?:Rest)?Controller\\b");
    role(text, refs, classes, "Services", "@Service\\b");
    role(text, refs, classes, "Repositories", "@Repository\\b|\\b(?:Jpa|Crud)Repository\\s*<");
    role(text, refs, classes, "JPA entities", "@Entity\\b");
    if (refs.isEmpty()) role(text, refs, classes, "Java declarations", ".");
    var endpoints = endpoints();
    if (!endpoints.isEmpty()) {
      text.append("\n")
          .append(endpoints.size())
          .append(" mapped methods. Examples from the source\n");
      endpoints.stream()
          .sorted(
              Comparator.comparing((SourceUnit u) -> !u.body.contains("@PostMapping"))
                  .thenComparing(u -> u.symbol))
          .limit(5)
          .forEach(
              u -> {
                if (!refs.contains(u)) refs.add(u);
                text.append("• ")
                    .append(u.symbol)
                    .append(" [")
                    .append(refs.indexOf(u) + 1)
                    .append("]");
                var links = Arrays.asList(u.links.split(" "));
                source.stream()
                    .filter(
                        candidate ->
                            candidate.symbol.contains(".") && links.contains(candidate.symbol))
                    .filter(
                        candidate ->
                            !candidate.symbol.split("[.]")[0].equals(u.symbol.split("[.]")[0]))
                    .findFirst()
                    .ifPresent(
                        target -> {
                          if (!refs.contains(target)) refs.add(target);
                          text.append(" calls ")
                              .append(target.symbol)
                              .append(" [")
                              .append(refs.indexOf(target) + 1)
                              .append("]");
                        });
                text.append("\n");
              });
    }
    text.append("\n")
        .append(summary())
        .append("\nActive profiles and runtime paths are unverified.");
    return new Overview(text.toString(), List.copyOf(refs), false);
  }

  private void role(
      StringBuilder text,
      List<SourceUnit> refs,
      List<SourceUnit> classes,
      String label,
      String expression) {
    var pattern = Pattern.compile(expression);
    var matches = classes.stream().filter(u -> pattern.matcher(u.body).find()).toList();
    if (matches.isEmpty()) return;
    text.append(label).append(" (").append(matches.size()).append(")  ");
    var examples = new StringJoiner(", ");
    for (var unit : matches.stream().limit(5).toList()) {
      if (!refs.contains(unit)) refs.add(unit);
      boolean duplicate =
          matches.stream().anyMatch(other -> other != unit && unit.symbol.equals(other.symbol));
      String name = duplicate ? unit.path : unit.symbol;
      examples.add(name + " [" + (refs.indexOf(unit) + 1) + "]");
    }
    text.append(examples).append("\n");
  }

  public String summary() {
    return source.stream().map(u -> u.path).distinct().count()
        + " Java files in scope. Explicit table or query references: "
        + String.join(", ", tables().stream().limit(35).toList());
  }

  public List<SourceUnit> focus(List<SourceUnit> ranked, List<String> tables) {
    Set<SourceUnit> selected = new LinkedHashSet<>();
    ranked.stream().filter(source::contains).limit(3).forEach(selected::add);
    selected.addAll(references(tables));
    ranked.stream().filter(source::contains).limit(8).forEach(selected::add);
    if (selected.isEmpty()) selected.addAll(ranked);
    return selected.stream().limit(10).toList();
  }
}
