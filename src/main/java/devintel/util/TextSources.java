package devintel.util;

import devintel.entity.SourceUnit;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Line-preserving excerpts for web pages, documentation and other source languages. */
public final class TextSources {
  private static final Pattern PAGE = Pattern.compile("(?i).*\\.html?$");
  private static final Pattern TAG =
      Pattern.compile(
          "(?is)<(title|h1|h2|button)\\b[^>]*>(.{1,500}?)</\\1\\s*>|<(script|link|a|form|img)\\b([^>]{0,1000})>");
  private static final Pattern TARGET =
      Pattern.compile("(?i)\\b(?:src|href|action)\\s*=\\s*[\"']?([^\"'\\s>]+)");
  private final List<SourceUnit> text;
  private final List<String> paths;

  public TextSources(List<SourceUnit> units) {
    text =
        units.stream()
            .filter(SourceUnit::textSource)
            .sorted(
                Comparator.comparing((SourceUnit u) -> u.path).thenComparingInt(u -> u.firstLine))
            .toList();
    paths = units.stream().map(u -> u.path).distinct().sorted().toList();
  }

  public List<String> paths() {
    return paths;
  }

  public boolean present() {
    return !text.isEmpty();
  }

  public static void chunk(String path, String body, List<SourceUnit> result) {
    String[] lines = body.split("\\R");
    String symbol = path.substring(path.lastIndexOf('/') + 1);
    for (int start = 0; start < lines.length; ) {
      int end = start;
      var snippet = new StringJoiner("\n");
      while (end < lines.length && end - start < 70 && snippet.length() < 4000)
        snippet.add(lines[end++]);
      String value = snippet.toString();
      for (int offset = 0; offset < value.length(); ) {
        int limit = Math.min(value.length(), offset + 16000);
        if (limit < value.length() && Character.isHighSurrogate(value.charAt(limit - 1))) limit--;
        String part = value.substring(offset, limit);
        int first =
            start + 1 + (int) value.substring(0, offset).chars().filter(c -> c == '\n').count();
        int last = first + (int) part.chars().filter(c -> c == '\n').count();
        result.add(new SourceUnit(symbol, path, first, last, part, "Text source · " + path, ""));
        offset = limit;
      }
      start = end;
    }
  }

  public List<SourceUnit> find(String question) {
    String q = question.toLowerCase(Locale.ROOT);
    String exact =
        text.stream()
            .map(u -> u.path)
            .filter(path -> q.contains(path.toLowerCase(Locale.ROOT)))
            .max(Comparator.comparingInt(String::length))
            .orElse(null);
    Set<String> words = new HashSet<>(Arrays.asList(q.split("[^a-z0-9_]+")));
    words.removeIf(
        w ->
            w.length() < 3
                || Set.of(
                        "how", "what", "the", "from", "this", "that", "project", "does", "show",
                        "file", "which", "are", "where", "explain", "used", "for", "and", "give",
                        "list", "work", "website", "page")
                    .contains(w));
    var scores = new HashMap<SourceUnit, Integer>();
    for (var unit : text) {
      if (exact != null && !unit.path.equals(exact)) continue;
      int score = exact == null ? 0 : 100;
      String body = unit.body.toLowerCase(Locale.ROOT);
      String path = unit.path.toLowerCase(Locale.ROOT);
      for (String word : words) {
        String term = word.replaceFirst("(?<!s)s$", "");
        if (path.contains(term)) score += 4;
        if (body.contains(term)) score += 2;
      }
      if (PAGE.matcher(path).matches()
          && q.matches(
              ".*\\b(pages?|title|scripts?|images?|links?|buttons?|stylesheets?|forms?|headings?|website|html)\\b.*"))
        score += 10;
      if (score > 0) scores.put(unit, score);
    }
    if (scores.isEmpty())
      throw new devintel.exception.Problem(
          "No matching indexed files. Choose a file from Project index or name a symbol in it.");
    return text.stream()
        .filter(scores::containsKey)
        .sorted(Comparator.<SourceUnit>comparingInt(scores::get).reversed())
        .limit(8)
        .toList();
  }

  public String facts(List<SourceUnit> excerpts) {
    var answer = new StringBuilder("Indexed source");
    for (int i = 0; i < excerpts.size(); i++) {
      var u = excerpts.get(i);
      var details = PAGE.matcher(u.path).matches() ? details(u) : Set.<String>of();
      answer.append("\n").append(u.path).append(" [").append(i + 1).append("] · ");
      if (!details.isEmpty()) answer.append(String.join(" · ", details));
      else
        answer.append(
            u.body
                .lines()
                .filter(l -> !l.isBlank())
                .findFirst()
                .orElse("")
                .strip()
                .replaceFirst("(?s)^(.{1,120}).*$", "$1"));
    }
    return answer.toString();
  }

  public boolean relevant(String question) {
    if (!present()) return false;
    String q = question.toLowerCase(Locale.ROOT);
    return q.matches(
            "(?s).*\\b(html|css|javascript|typescript|python|website|webpage|web"
                + " page|homepage|pages?|scripts?|stylesheets?|forms?|buttons?|title|files?|readme|links?|headings?|images?|folders?|tech"
                + " stack)\\b.*")
        || text.stream().anyMatch(u -> q.contains(u.symbol.toLowerCase(Locale.ROOT)));
  }

  public boolean webOverview(String question) {
    return question.matches("(?is).*\\b(website|webpage|web page|homepage|site|html project)\\b.*")
        && question.matches(
            "(?is).*\\b(about|explain|work[s]?|overview|summari[sz]e|do|purpose|describe)\\b.*");
  }

  public ProjectContext.Overview overview(String question) {
    var refs = new ArrayList<SourceUnit>();
    var output = new StringBuilder("Project in brief\n");
    var types =
        paths.stream()
            .collect(
                Collectors.groupingBy(
                    p -> {
                      String file = p.substring(p.lastIndexOf('/') + 1);
                      return file.contains(".")
                          ? file.substring(file.lastIndexOf('.') + 1).toUpperCase(Locale.ROOT)
                          : "Other";
                    },
                    TreeMap::new,
                    Collectors.counting()));
    output
        .append(paths.size())
        .append(paths.size() == 1 ? " indexed file · " : " indexed files · ");
    output.append(
        types.entrySet().stream()
            .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
            .limit(8)
            .map(e -> e.getValue() + " " + e.getKey())
            .collect(Collectors.joining(", ")));
    text.stream()
        .filter(u -> u.symbol.matches("(?i)readme(?:\\.md|\\.rst|\\.txt)?"))
        .min(Comparator.comparingInt(u -> u.path.length()))
        .ifPresent(
            u -> {
              u.body
                  .lines()
                  .map(String::strip)
                  .filter(
                      l ->
                          l.length() > 15
                              && !l.startsWith("#")
                              && !l.startsWith("<")
                              && !l.startsWith("!"))
                  .findFirst()
                  .ifPresent(
                      line -> {
                        refs.add(u);
                        String summary = line.replaceAll("\\[([^\\]]+)]\\([^)]*\\)", "$1");
                        output
                            .append("\nREADME · ")
                            .append(summary, 0, Math.min(320, summary.length()))
                            .append(" [1]");
                      });
            });
    var pages =
        text.stream()
            .filter(u -> PAGE.matcher(u.path).matches())
            .sorted(Comparator.comparing((SourceUnit u) -> !u.symbol.matches("(?i)index\\.html?")))
            .toList();
    for (var page : pages) {
      if (refs.size() >= 8) break;
      var details = details(page);
      if (details.isEmpty() && page.firstLine > 1) continue;
      refs.add(page);
      output.append("\n").append(page.path).append(" [").append(refs.size()).append("]");
      if (!details.isEmpty()) output.append(" · ").append(String.join(" · ", details));
    }
    boolean needsExplanation =
        refs.isEmpty() && !question.matches("(?is).*\\b(files|folders|languages|tech stack)\\b.*");
    if (refs.isEmpty() || question.matches("(?is).*\\b(files|folders|languages|tech stack)\\b.*")) {
      var seen = new HashSet<String>();
      for (var unit : text) {
        if (refs.size() >= 10) break;
        if (!seen.add(unit.path) || refs.contains(unit)) continue;
        refs.add(unit);
        output.append("\n").append(unit.path).append(" [").append(refs.size()).append("]");
      }
    }
    return new ProjectContext.Overview(output.toString(), List.copyOf(refs), needsExplanation);
  }

  static Set<String> details(SourceUnit unit) {
    var details = new LinkedHashSet<String>();
    var matcher = TAG.matcher(unit.body.replaceAll("(?s)<!--.*?-->", ""));
    while (matcher.find() && details.size() < 10) {
      if (matcher.group(1) != null) {
        String label = matcher.group(2).replaceAll("<[^>]+>", "").replaceAll("\\s+", " ").strip();
        if (!label.isBlank())
          details.add(
              matcher.group(1) + " “" + label.substring(0, Math.min(110, label.length())) + "”");
      } else {
        var target = TARGET.matcher(matcher.group(4));
        String kind =
            switch (matcher.group(3).toLowerCase(Locale.ROOT)) {
              case "a" -> "link";
              case "img" -> "image";
              case "link" -> "resource";
              default -> matcher.group(3);
            };
        String value = target.find() ? target.group(1) : "";
        if (value.length() < 160) details.add((kind + " " + value).strip());
      }
    }
    return details;
  }
}
