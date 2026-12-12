package devintel;

import static org.junit.jupiter.api.Assertions.*;

import devintel.util.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class ChatTest {
  @Test
  void separateCodeAndRead() {
    var intent =
        ChatIntent.parse(
            "Explain how the owner is created and show me rows from owners where id = 3");
    assertEquals("Explain how the owner is created", intent.code());
    assertEquals("show me rows from owners where id = 3", intent.data());
    var reversed = ChatIntent.parse("Show orders where id = 5 and explain how this table is used");
    assertEquals("Show orders where id = 5", reversed.data());
    assertNotNull(reversed.code());
  }

  @Test
  void sourceRequestsDoNotTriggerReads() {
    for (String q :
        List.of(
            "Which tables are used?",
            "Show me the code for order creation",
            "List all tables",
            "How does this project work?",
            "Show which API uses this table")) assertNull(ChatIntent.parse(q).data(), q);
    assertTrue(ChatIntent.parse("How does this project work?").overview());
  }

  @Test
  void tableNamesComeFromAnnotationsNotJpqlEntities() {
    var units =
        new JavaAnalyzer()
            .parse(
                Map.of(
                    "Example.java",
                    """
                    @Entity @Table(name="books") class Book { }
                    interface Books extends JpaRepository<Book,Long> {
                    @Query("select b from Book b") List<Book> findBooks();
                    }
                    """));
    var project = new ProjectContext(units);
    assertEquals(Set.of("books"), project.tables());
    assertEquals("Book", project.references(List.of("BOOKS")).getFirst().symbol);
  }
}
