package devintel.service.impl;

import devintel.entity.SourceUnit;
import devintel.exception.Problem;
import devintel.util.JavaAnalyzer;
import devintel.util.TextSources;
import java.util.*;
import org.springframework.stereotype.Component;

@Component
final class SourceParser {
  private final JavaAnalyzer analyzer;

  SourceParser(JavaAnalyzer analyzer) {
    this.analyzer = analyzer;
  }

  record ParsedSources(List<SourceUnit> units, int textFiles, int javaFallbacks) {}

  ParsedSources parse(Map<String, String> files) {
    var javaFiles = selectJavaFiles(files);
    List<SourceUnit> units =
        javaFiles.isEmpty() ? new ArrayList<>() : analyzer.parse(javaFiles, true);
    Set<String> parsedPaths = new HashSet<>();
    units.forEach(unit -> parsedPaths.add(unit.path));

    // Files without Java declarations remain searchable as text.
    for (var file : files.entrySet()) {
      if (!parsedPaths.contains(file.getKey())) {
        TextSources.chunk(file.getKey(), file.getValue(), units);
      }
    }
    if (units.isEmpty() || units.size() > 10000) {
      throw new Problem(
          "Select a smaller project with up to 10,000 declarations and text excerpts.");
    }

    int parsedJavaFiles = parsedPaths.size();
    return new ParsedSources(
        units, files.size() - parsedJavaFiles, javaFiles.size() - parsedJavaFiles);
  }

  private Map<String, String> selectJavaFiles(Map<String, String> files) {
    var javaFiles = new LinkedHashMap<String, String>();
    for (var file : files.entrySet()) {
      if (file.getKey().toLowerCase(Locale.ROOT).endsWith(".java")) {
        javaFiles.put(file.getKey(), file.getValue());
      }
    }
    return javaFiles;
  }
}
