package devintel.dao.impl;

import devintel.config.Target;
import devintel.dao.AssetDao;
import devintel.dto.response.*;
import devintel.dto.response.Catalog.*;
import devintel.exception.Problem;
import devintel.validation.StatementPlan;
import java.sql.*;
import java.util.*;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.stereotype.Repository;

@Repository
public class PostgresDao implements AssetDao {
  private final Target target;

  public PostgresDao(Target target) {
    this.target = target;
  }

  private interface Work<T> {
    T run(Connection connection) throws SQLException;
  }

  private <T> T read(Work<T> work) {
    try (var c = target.connect()) {
      c.setReadOnly(true);
      c.setAutoCommit(false);
      try (var statement = c.createStatement()) {
        statement.execute("SET LOCAL search_path=pg_catalog");
        statement.execute("SET LOCAL statement_timeout='5s'");
        statement.execute("SET LOCAL lock_timeout='2s'");
        try (var check =
            c.prepareStatement(
                """
SELECT rolsuper OR rolcreatedb OR rolcreaterole OR rolreplication OR rolbypassrls
OR current_setting('transaction_read_only') <> 'on'
OR has_schema_privilege(?, 'CREATE')
OR EXISTS (SELECT 1 FROM pg_class c JOIN pg_namespace n ON n.oid=c.relnamespace
WHERE n.nspname NOT IN ('pg_catalog','information_schema') AND relkind IN ('r','p','v','m','f')
AND (has_table_privilege(c.oid,'INSERT,UPDATE,DELETE,TRUNCATE,TRIGGER,REFERENCES')
OR has_any_column_privilege(c.oid,'INSERT,UPDATE,REFERENCES')))
FROM pg_roles WHERE rolname=current_user
""")) {
          check.setString(1, target.schema);
          try (var rs = check.executeQuery()) {
            if (!rs.next() || rs.getBoolean(1))
              throw new Problem(
                  "Target role has elevated or write privileges. Use a dedicated SELECT-only"
                      + " account.");
          }
        }
        T value = work.run(c);
        c.rollback();
        return value;
      }
    } catch (SQLException | DataAccessException e) {
      Throwable root = e;
      while (root.getCause() != null) root = root.getCause();
      String state =
          root instanceof SQLException sql ? Objects.toString(sql.getSQLState(), "") : "";
      if (state.startsWith("08")
          || state.startsWith("28")
          || state.equals("3D000")
          || root instanceof java.io.IOException)
        throw new Problem(
            HttpStatus.SERVICE_UNAVAILABLE,
            "Cannot connect to target PostgreSQL. Check host, database, TLS and reader"
                + " credentials.");
      throw new Problem(
          switch (state) {
            case "57014", "55P03" -> "Query timed out or a table is locked. Narrow the filter.";
            case "42501" -> "Reader lacks schema USAGE or table SELECT.";
            case "42P01", "42703" -> "Table or column changed. Refresh the schema.";
            default ->
                "PostgreSQL rejected the query. Check column types and values (SQLSTATE "
                    + state
                    + ").";
          });
    }
  }

  public Catalog discover() {
    return read(
        c -> {
          var metadata = c.getMetaData();
          Map<String, Table> tables = new TreeMap<>();
          List<Link> links = new ArrayList<>();
          try (var rs =
              metadata.getTables(
                  null,
                  target.schema.replace("_", "\\_"),
                  "%",
                  new String[] {"TABLE", "VIEW", "PARTITIONED TABLE"})) {
            while (rs.next()) {
              String name = rs.getString("TABLE_NAME");
              if (!target.schema.equals(rs.getString("TABLE_SCHEM"))
                  || !target.tables.contains(name)
                  || !name.matches("[A-Za-z_][A-Za-z0-9_]*")) continue;
              Map<String, String> columns = new LinkedHashMap<>();
              List<String> keys = new ArrayList<>(), indexes = new ArrayList<>();
              try (var cols =
                  metadata.getColumns(
                      null, target.schema.replace("_", "\\_"), name.replace("_", "\\_"), "%")) {
                while (cols.next())
                  columns.put(cols.getString("COLUMN_NAME"), cols.getString("TYPE_NAME"));
              }
              try (var pk = metadata.getPrimaryKeys(null, target.schema, name)) {
                while (pk.next()) keys.add(pk.getString("COLUMN_NAME"));
              }
              try (var idx = metadata.getIndexInfo(null, target.schema, name, false, false)) {
                while (idx.next())
                  indexes.add(
                      idx.getString("INDEX_NAME") + " (" + idx.getString("COLUMN_NAME") + ")");
              }
              Map<String, List<Link>> constraints = new HashMap<>();
              try (var fk = metadata.getImportedKeys(null, target.schema, name)) {
                while (fk.next())
                  if (target.schema.equals(fk.getString("PKTABLE_SCHEM")))
                    constraints
                        .computeIfAbsent(fk.getString("FK_NAME"), k -> new ArrayList<>())
                        .add(
                            new Link(
                                name,
                                fk.getString("FKCOLUMN_NAME"),
                                fk.getString("PKTABLE_NAME"),
                                fk.getString("PKCOLUMN_NAME")));
              }
              constraints.values().stream()
                  .filter(group -> group.size() == 1)
                  .forEach(links::addAll);
              tables.put(name, new Table(rs.getString("TABLE_TYPE"), columns, keys, indexes));
            }
          }
          links.removeIf(link -> !tables.containsKey(link.parent()));
          if (tables.isEmpty())
            throw new Problem("No allowed tables found. Check TARGET_SCHEMA and TARGET_TABLES.");
          return new Catalog(target.schema, tables, links);
        });
  }

  public QueryResult execute(StatementPlan plan) {
    return read(
        c -> {
          var jdbc = new NamedParameterJdbcTemplate(new SingleConnectionDataSource(c, true));
          jdbc.getJdbcTemplate().setMaxRows(100);
          jdbc.getJdbcTemplate().setQueryTimeout(5);
          long start = System.nanoTime();
          var rows = jdbc.queryForList(plan.sql(), plan.parameters());
          return new QueryResult(
              plan.sql(),
              plan.parameters(),
              plan.explanation(),
              false,
              rows,
              rows.size(),
              (System.nanoTime() - start) / 1000000);
        });
  }
}
