package devintel;

import static org.junit.jupiter.api.Assertions.*;

import devintel.entity.SourceUnit;
import devintel.exception.Problem;
import devintel.util.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProjectImportTest {
  @TempDir Path root;

  @Test
  void htmlOnlyHasPageEvidenceAndNoFakeJavaApi() throws Exception {
    Files.writeString(
        root.resolve("index.html"),
        "<title>My café</title>\n"
            + "<h1>Menu</h1>\n"
            + "<link href='main.css'>\n"
            + "<form action='/order'>\n"
            + "<script src='app.js'></script>");
    var files = new ProjectReader(root.toString()).load(".");
    var units = new ArrayList<SourceUnit>();
    files.forEach((path, body) -> TextSources.chunk(path, body, units));
    var project = new ProjectContext(units);
    var answer = project.documents.overview("Explain this website");
    assertTrue(
        answer.text().contains("My café")
            && answer.text().contains("main.css")
            && answer.text().contains("app.js")
            && answer.text().contains("/order"));
    assertEquals(5, answer.evidence().getFirst().lastLine);
    assertTrue(project.endpoints().isEmpty());
    assertTrue(project.flow("Trace the project flow").isEmpty());
  }

  @Test
  void preservesLineNumbersAndSeparatesLanguages() {
    var units = new ArrayList<SourceUnit>();
    TextSources.chunk("script.js", "// hello\r\n".repeat(70) + "const total = 3;", units);
    TextSources.chunk("README.md", "@Table(name=\"not_a_table\") @PostMapping", units);
    var project = new ProjectContext(units);
    assertEquals(71, project.documents.find("total").getFirst().firstLine);
    assertTrue(project.tables().isEmpty());
    assertTrue(project.endpoints().isEmpty());
  }

  @Test
  void skipsBinaryFilesSecretsAndDependenciesInZip() throws Exception {
    var stream = new ByteArrayOutputStream();
    try (var zip = new ZipOutputStream(stream)) {
      for (String path :
          List.of(
              "site/index.html",
              "site/.env",
              "site/key.pem",
              "site/node_modules/vendor.js",
              "../unsafe.txt",
              "site/.git/config",
              "site/picture.png",
              "site/secret.json",
              "site/binary.data")) {
        zip.putNextEntry(new ZipEntry(path));
        zip.write(path.endsWith(".data") ? new byte[] {0, 1} : path.getBytes());
        zip.closeEntry();
      }
    }
    var reader = new ProjectReader(root.toString());
    var imported = reader.archive(new ByteArrayInputStream(stream.toByteArray()));
    assertEquals(Set.of("site/index.html"), imported.files().keySet());
    assertThrows(
        Problem.class, () -> reader.archive(new ByteArrayInputStream(new byte[] {0, 1, 2})));
    assertThrows(Problem.class, () -> reader.read("https://github.com.example.org/org/repo"));
  }

  @Test
  void syntaxErrorDoesNotRemoveOtherJavaDeclarations() {
    var units =
        new JavaAnalyzer()
            .parse(
                Map.of(
                    "Valid.java",
                    "class Valid {void index(){}}",
                    "Bad.java",
                    "class Bad { void f( { }"),
                true);
    assertEquals(2, units.size());
    assertTrue(units.stream().allMatch(u -> u.path.equals("Valid.java")));
  }

  @Test
  void generatedOutputAndLargeAssetsDoNotBlockLocalSource() throws Exception {
    Files.writeString(root.resolve("main.py"), "print('ok')");
    Files.write(root.resolve("large.txt"), new byte[1_000_001]);
    Files.writeString(Files.createDirectories(root.resolve("build")).resolve("bundle.js"), "skip");
    var result = new ProjectReader(root.toString()).read(".");
    assertEquals(Set.of("main.py"), result.files().keySet());
    assertEquals(1, result.skipped());
  }
}
