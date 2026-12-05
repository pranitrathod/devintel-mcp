package io.devintel.mcpserver;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RepositoryCatalogTest {
    @Test
    void readsExactSourceMetadata() throws Exception {
        String rows = "example.Foo\tCLASS\tmodule/src/main/java/Foo.java\t7\n"
                + "example.Foo.Entry\tRECORD\tmodule/src/main/java/Foo.java\t12\n";
        var types = RepositoryCatalog.read(new ByteArrayInputStream(rows.getBytes(StandardCharsets.UTF_8)));
        assertEquals(2, types.size());
        assertEquals("example.Foo.Entry", types.get(1).name());
        assertEquals(12, types.get(1).line());
        assertEquals("RECORD", types.get(1).kind());
    }

    @Test
    void rejectsEmptyCatalog() {
        assertThrows(java.io.IOException.class, () -> RepositoryCatalog.read(new ByteArrayInputStream(new byte[0])));
    }

    @Test
    void distinguishesInventoryFromRunbookQuestions() {
        assertTrue(RepositoryCatalog.isInventoryQuestion("Which Java class used in this project?"));
        assertTrue(RepositoryCatalog.isInventoryQuestion("List all Java classes"));
        assertTrue(RepositoryCatalog.isInventoryQuestion("What classes are defined in this repository?"));
        assertFalse(RepositoryCatalog.isInventoryQuestion("Kafka consumer lag"));
        assertFalse(RepositoryCatalog.isInventoryQuestion("Which class handles Kafka?"));
        assertFalse(RepositoryCatalog.isInventoryQuestion("What is Java class loading?"));
    }
}
