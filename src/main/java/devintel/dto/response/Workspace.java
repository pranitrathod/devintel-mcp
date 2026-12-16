package devintel.dto.response;

import devintel.entity.SourceUnit;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

public record Workspace(
    int declarations,
    String database,
    Set<String> tables,
    long revision,
    boolean assetExamples,
    String displayName,
    String application,
    List<String> files,
    List<Endpoint> endpoints) {

  /** Only send navigation metadata to the landing page, never the method bodies. */
  public record Endpoint(String verb, String symbol, String path, int line) {
    private static final Pattern MAPPING =
        Pattern.compile("@(Get|Post|Put|Delete|Patch|Request)Mapping\\b");

    public static Endpoint from(SourceUnit method) {
      var annotation = MAPPING.matcher(method.body);
      String verb = annotation.find() ? annotation.group(1) : "Request";
      return new Endpoint(
          verb.equals("Request") ? "MAP" : verb.toUpperCase(java.util.Locale.ROOT),
          method.symbol,
          method.path,
          method.firstLine);
    }
  }
}
