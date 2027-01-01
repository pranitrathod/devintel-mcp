package devintel.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "devintel_account")
public class Account {
  @Id @GeneratedValue private Long id;

  @Column(length = 40, unique = true, nullable = false)
  private String username;

  @Column(nullable = false)
  private String passwordHash;

  protected Account() {}

  public Account(String username, String passwordHash) {
    this.username = username;
    this.passwordHash = passwordHash;
  }

  public String username() {
    return username;
  }

  public String passwordHash() {
    return passwordHash;
  }
}
