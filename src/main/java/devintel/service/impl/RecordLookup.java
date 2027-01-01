package devintel.service.impl;

import devintel.config.Target;
import devintel.dao.AssetDao;
import devintel.dto.response.Catalog;
import devintel.dto.response.QueryResult;
import devintel.exception.Problem;
import devintel.service.SqlService;
import devintel.util.ProjectContext;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** Resolve follow-up references against the configured database before running a read. */
@Component
public final class RecordLookup {
  private static final Pattern REFERENCE =
      Pattern.compile(
          "(?i)\\b(?:(?:this|that|the same) tables?|these tables|those tables|it|them)\\b");

  private final AssetDao reader;
  private final SqlService sql;
  private final Target target;

  RecordLookup(AssetDao reader, SqlService sql, Target target) {
    this.reader = reader;
    this.sql = sql;
    this.target = target;
  }

  static boolean refersToPreviousTable(String question) {
    return REFERENCE.matcher(question).find();
  }

  record Lookup(QueryResult result, Catalog catalog, List<String> tables) {}

  Lookup find(String request, List<String> names, ConversationTopic last, ProjectContext project) {
    if (refersToPreviousTable(request)) {
      var candidates = names.isEmpty() && last != null ? last.tables() : names;
      if (candidates.size() != 1)
        throw new Problem(
            "Which table do you mean? Specify one table name. " + String.join(", ", candidates));
      request = REFERENCE.matcher(request).replaceAll(candidates.getFirst());
    }
    var catalog = reader.discover();
    var explicit = project.mentioned(request, catalog.tables().keySet());
    verifyAvailableTables(project.mentioned(request, project.tables()), explicit);
    if (request.matches("(?i).*\\b(his|her|their|its|belonging to this|for this)\\b.*")) {
      request = relatedRecords(request, last, explicit, catalog);
    }
    var data = sql.query(request, catalog);
    return new Lookup(data, catalog, project.mentioned(data.sql(), catalog.tables().keySet()));
  }

  private void verifyAvailableTables(List<String> sourceTables, List<String> explicit) {
    for (String name : sourceTables)
      if (explicit.stream().noneMatch(name::equalsIgnoreCase))
        throw new Problem(
            "Source references "
                + name
                + " but it is unavailable in "
                + target.database
                + "."
                + target.schema
                + ". Check the configured database and allowlist.");
  }

  private String relatedRecords(
      String request, ConversationTopic last, List<String> explicit, Catalog catalog) {
    if (last == null || last.key() == null || explicit.size() != 1)
      throw new Problem("Specify the related table and the ID to look up.");
    var child = explicit.getFirst();
    var links =
        catalog.links().stream()
            .filter(
                f ->
                    f.parent().equals(last.tables().getFirst())
                        && f.referenced().equals(last.key())
                        && f.child().equals(child))
            .toList();
    if (links.size() != 1
        || !request.matches(
            "(?i)(?:show|get|list|fetch)(?: me)? (?:his|her|their|its) "
                + Pattern.quote(child)
                + "[.?]?"))
      throw new Problem("Specify the exact relationship and filter for this follow-up.");
    return "Show " + child + " where " + links.getFirst().column() + " = " + last.value();
  }

  record RequestedId(String column, String value) {}

  // Only remember a numeric primary key explicitly supplied by the user.
  RequestedId requestedId(String question, Lookup lookup) {
    var result = lookup.result();
    if (result.preview() || lookup.tables().size() != 1 || result.parameters().size() != 1)
      return null;
    var table = lookup.catalog().tables().get(lookup.tables().getFirst());
    if (table.primaryKey().size() != 1) return null;
    String column = table.primaryKey().getFirst();
    if (!result.sql().contains("." + quote(column) + " = :p0")) return null;
    String value = String.valueOf(result.parameters().get("p0"));
    if (!value.matches("[0-9]+")
        || !Pattern.compile("\\b" + value + "\\b").matcher(question).find()) return null;
    return new RequestedId(column, value);
  }

  private String quote(String identifier) {
    return "\"" + identifier + "\"";
  }
}
