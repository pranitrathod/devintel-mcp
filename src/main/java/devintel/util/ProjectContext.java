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
  private final Map<String, SourceUnit> mappings = new LinkedHashMap<>();
  public final long revision;

  public ProjectContext(List<SourceUnit> units) {
    revision = units.stream().mapToLong(u -> u.id == null ? 0 : u.id).max().orElse(0);
    var production = units.stream().filter(u -> !u.path.contains("src/test/")).toList();
    source = production.isEmpty() ? units : production;
    for (var u : source) {
      var match = MAPPING.matcher(u.body);
      while (match.find()) mappings.putIfAbsent(match.group(1).toLowerCase(Locale.ROOT), u);
    }
    for (var u : source) {
      if (u.body.contains("@Query") && !u.body.matches("(?s).*nativeQuery\\s*=\\s*true.*"))
        continue;
      var match = SQL.matcher(u.facts);
      while (match.find()) mappings.putIfAbsent(match.group(1).toLowerCase(Locale.ROOT), u);
    }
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

  public List<SourceUnit> overview() {
    Set<SourceUnit> picks = new LinkedHashSet<>();
    for (String marker :
        List.of(
            "@SpringBootApplication",
            "@RestController",
            "@Controller",
            "@Service",
            "@Repository",
            "JpaRepository",
            "@Entity",
            "@PostMapping",
            "@GetMapping")) {
      source.stream().filter(u -> u.body.contains(marker)).limit(2).forEach(picks::add);
    }
    if (picks.isEmpty())
      source.stream().filter(u -> !u.symbol.contains(".")).limit(8).forEach(picks::add);
    return List.copyOf(picks);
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
