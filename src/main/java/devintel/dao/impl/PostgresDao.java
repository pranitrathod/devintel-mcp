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
    try (Connection connection = target.connect()) {
      startReadOnlyTransaction(connection);
      verifyReaderPrivileges(connection);
      T result = work.run(connection);
      connection.rollback();
      return result;
    } catch (SQLException | DataAccessException failure) {
      throw databaseProblem(failure);
    }
  }

  private void startReadOnlyTransaction(Connection connection) throws SQLException {
    connection.setReadOnly(true);
    connection.setAutoCommit(false);
    try (Statement statement = connection.createStatement()) {
      statement.execute("SET LOCAL search_path=pg_catalog");
      statement.execute("SET LOCAL statement_timeout='5s'");
      statement.execute("SET LOCAL lock_timeout='2s'");
    }
  }

  private void verifyReaderPrivileges(Connection connection) throws SQLException {
    try (var check =
        connection.prepareStatement(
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
  }

  private Problem databaseProblem(Exception e) {
    Throwable root = e;
    while (root.getCause() != null) root = root.getCause();
    String state = root instanceof SQLException sql ? Objects.toString(sql.getSQLState(), "") : "";
    if (state.startsWith("08")
        || state.startsWith("28")
        || state.equals("3D000")
        || root instanceof java.io.IOException)
      return new Problem(
          HttpStatus.SERVICE_UNAVAILABLE,
          "Cannot connect to target PostgreSQL. Check host, database, TLS and reader"
              + " credentials.");
    return new Problem(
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

  @Override
  public Catalog discover() {
    return read(connection -> new CatalogReader(target).read(connection.getMetaData()));
  }

  @Override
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
