package devintel.config;

import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class Target {
  public final String host, database, schema, reader;
  public final int port;
  public final Set<String> tables;
  private final String password;

  public Target(
      @Value("${devintel.host}") String host,
      @Value("${devintel.port}") int port,
      @Value("${devintel.database}") String database,
      @Value("${devintel.schema}") String schema,
      @Value("${devintel.reader}") String reader,
      @Value("${devintel.reader-password}") String password,
      @Value("${devintel.tables}") Set<String> tables) {
    if (!host.matches("[a-zA-Z0-9.-]+")
        || !database.matches("[a-zA-Z0-9_-]+")
        || !schema.matches("[a-zA-Z_][a-zA-Z0-9_]*"))
      throw new IllegalArgumentException("Invalid target configuration");
    this.host = host;
    this.port = port;
    this.database = database;
    this.schema = schema;
    this.reader = reader;
    this.password = password;
    this.tables = Set.copyOf(tables);
  }

  public String qualifiedName() {
    return database + "." + schema;
  }

  public java.sql.Connection connect() throws java.sql.SQLException {
    String tls = Set.of("localhost", "127.0.0.1").contains(host) ? "disable" : "verify-full";
    return java.sql.DriverManager.getConnection(
        "jdbc:postgresql://"
            + host
            + ":"
            + port
            + "/"
            + database
            + "?connectTimeout=4&socketTimeout=12&logServerErrorDetail=false&sslmode="
            + tls,
        reader,
        password);
  }
}
