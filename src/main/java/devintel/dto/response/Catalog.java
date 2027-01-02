package devintel.dto.response;

import java.util.*;

public record Catalog(String schema, Map<String, Table> tables, List<Link> links) {
  public record Table(
      String type, Map<String, String> columns, List<String> primaryKey, List<String> indexes) {}

  public record Link(String child, String column, String parent, String referenced) {}

  public String describe() {
    var text = new StringBuilder();
    tables.forEach((name, t) -> text.append(name).append(t.columns).append("\n"));
    for (var fk : links)
      text.append(fk.child + "." + fk.column + " -> " + fk.parent + "." + fk.referenced + "\n");
    return text.toString();
  }
}
