package devintel.entity;

import jakarta.persistence.*;

@Entity
@Table(
    name = "source_unit",
    indexes = {@Index(columnList = "symbol"), @Index(columnList = "owner, id")})
public class SourceUnit {
  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE)
  public Long id;

  @Column(columnDefinition = "text")
  public String symbol;

  @Column(columnDefinition = "text")
  public String path;

  public int firstLine;
  public int lastLine;

  @Column(columnDefinition = "text")
  public String body;

  @Column(columnDefinition = "text")
  public String facts;

  @Column(columnDefinition = "text")
  public String links;

  @Column(columnDefinition = "text")
  @com.fasterxml.jackson.annotation.JsonIgnore
  public String embedding;

  // Rows from before login was introduced remain unassigned and inaccessible.
  @Column(length = 40, updatable = false)
  @com.fasterxml.jackson.annotation.JsonIgnore
  private String owner;

  public void assignTo(String username) {
    owner = username;
  }

  protected SourceUnit() {}

  public SourceUnit(
      String symbol, String path, int first, int last, String body, String facts, String links) {
    this.symbol = symbol;
    this.path = path;
    firstLine = first;
    lastLine = last;
    this.body = body;
    this.facts = facts;
    this.links = links;
  }

  public boolean textSource() {
    return facts.startsWith("Text source");
  }

  public String citation() {
    return path + ":" + firstLine + "-" + lastLine + " " + symbol;
  }
}
