package devintel.dao.impl;

import devintel.config.Target;
import devintel.dto.response.Catalog;
import devintel.dto.response.Catalog.Link;
import devintel.dto.response.Catalog.Table;
import devintel.exception.Problem;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.util.*;

final class CatalogReader {
  private final Target target;
  private final String schemaPattern;

  CatalogReader(Target target) {
    this.target = target;
    this.schemaPattern = escapePattern(target.schema);
  }

  Catalog read(DatabaseMetaData metadata) throws SQLException {
    Map<String, Table> tables = new TreeMap<>();
    List<Link> links = new ArrayList<>();
    String[] types = {"TABLE", "VIEW", "PARTITIONED TABLE"};
    try (var rows = metadata.getTables(null, schemaPattern, "%", types)) {
      while (rows.next()) {
        String name = rows.getString("TABLE_NAME");
        if (!isAllowed(rows.getString("TABLE_SCHEM"), name)) continue;

        tables.put(
            name,
            new Table(
                rows.getString("TABLE_TYPE"),
                columns(metadata, name),
                primaryKey(metadata, name),
                indexes(metadata, name)));
        links.addAll(singleColumnForeignKeys(metadata, name));
      }
    }
    if (tables.isEmpty())
      throw new Problem("No allowed tables found. Check TARGET_SCHEMA and TARGET_TABLES.");
    links.removeIf(link -> !tables.containsKey(link.parent()));
    return new Catalog(target.schema, tables, links);
  }

  private boolean isAllowed(String schema, String name) {
    return target.schema.equals(schema)
        && target.tables.contains(name)
        && name.matches("[A-Za-z_][A-Za-z0-9_]*");
  }

  private Map<String, String> columns(DatabaseMetaData metadata, String table) throws SQLException {
    Map<String, String> columns = new LinkedHashMap<>();
    try (var rows = metadata.getColumns(null, schemaPattern, escapePattern(table), "%")) {
      while (rows.next()) columns.put(rows.getString("COLUMN_NAME"), rows.getString("TYPE_NAME"));
    }
    return columns;
  }

  private List<String> primaryKey(DatabaseMetaData metadata, String table) throws SQLException {
    List<String> keys = new ArrayList<>();
    try (var rows = metadata.getPrimaryKeys(null, target.schema, table)) {
      while (rows.next()) keys.add(rows.getString("COLUMN_NAME"));
    }
    return keys;
  }

  private List<String> indexes(DatabaseMetaData metadata, String table) throws SQLException {
    List<String> indexes = new ArrayList<>();
    try (var rows = metadata.getIndexInfo(null, target.schema, table, false, false)) {
      while (rows.next()) {
        indexes.add(rows.getString("INDEX_NAME") + " (" + rows.getString("COLUMN_NAME") + ")");
      }
    }
    return indexes;
  }

  private List<Link> singleColumnForeignKeys(DatabaseMetaData metadata, String table)
      throws SQLException {
    Map<String, List<Link>> constraints = new LinkedHashMap<>();
    try (var rows = metadata.getImportedKeys(null, target.schema, table)) {
      while (rows.next()) {
        if (!target.schema.equals(rows.getString("PKTABLE_SCHEM"))) continue;
        var link =
            new Link(
                table,
                rows.getString("FKCOLUMN_NAME"),
                rows.getString("PKTABLE_NAME"),
                rows.getString("PKCOLUMN_NAME"));
        constraints.computeIfAbsent(rows.getString("FK_NAME"), key -> new ArrayList<>()).add(link);
      }
    }
    // A single column from a composite key cannot identify a related row.
    return constraints.values().stream()
        .filter(group -> group.size() == 1)
        .map(List::getFirst)
        .toList();
  }

  // Underscores are wildcards in JDBC metadata patterns.
  private static String escapePattern(String identifier) {
    return identifier.replace("_", "\\_");
  }
}
