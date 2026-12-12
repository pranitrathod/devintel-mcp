package devintel.util;

import devintel.exception.Problem;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.zip.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class ProjectReader {
  private final Path root;

  public ProjectReader(@Value("${devintel.source-root}") String root) {
    this.root = Path.of(root);
  }

  public Map<String, String> load(String path) {
    Map<String, String> files = new LinkedHashMap<>();
    try {
      if (path.startsWith("https://github.com/")) github(path, files);
      else {
        Path base = root.toRealPath();
        Path project = base.resolve(path).toRealPath();
        if (!project.startsWith(base) || !Files.isDirectory(project))
          throw new Problem("Select a directory inside SOURCE_ROOT.");
        try (var paths = Files.walk(project, 35)) {
          for (Path file :
              paths.filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS)).toList()) {
            String relative = project.relativize(file).toString().replace('\\', '/');
            if (accept(relative))
              try (var in = Files.newInputStream(file)) {
                add(files, relative, in);
              }
          }
        }
      }
    } catch (IOException | InvalidPathException e) {
      throw new Problem(
          "Cannot read project. Check SOURCE_ROOT, folder permissions or GitHub access.");
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new Problem("Import interrupted.");
    }
    if (files.isEmpty()) throw new Problem("No Java files found in project.");
    return files;
  }

  private void github(String path, Map<String, String> files)
      throws IOException, InterruptedException {
    String repo = path.substring("https://github.com/".length()).replaceFirst("\\.git$", "");
    if (!repo.matches("[a-zA-Z0-9_-]+/[a-zA-Z0-9_][a-zA-Z0-9_.-]*"))
      throw new Problem("Use https://github.com/owner/repository");
    var request =
        HttpRequest.newBuilder(URI.create("https://codeload.github.com/" + repo + "/zip/HEAD"))
            .timeout(Duration.ofSeconds(45));
    String token = System.getenv("GITHUB_READ_TOKEN");
    if (token != null) request.header("Authorization", "Bearer " + token);
    try (var client = HttpClient.newHttpClient()) {
      var response = client.send(request.build(), HttpResponse.BodyHandlers.ofInputStream());
      try (var zip = new ZipInputStream(response.body())) {
        if (response.statusCode() != 200)
          throw new Problem(
              "GitHub archive unavailable. Check permissions or import a local checkout.");
        long total = 0;
        for (ZipEntry entry; (entry = zip.getNextEntry()) != null; ) {
          String name = entry.getName();
          if (accept(name)) add(files, name, zip);
          else if (zip.readNBytes(8000001).length > 8000000)
            throw new Problem("Large archive entry. Import a local module.");
          total += Math.max(0, entry.getSize());
          if (total > 50000000) throw new Problem("Archive exceeds 50 MB. Import a local module.");
        }
      }
    }
  }

  private boolean accept(String name) {
    return name.endsWith(".java") && !name.matches("(.*/)?(target|build|out|\\.git)/.*");
  }

  private void add(Map<String, String> files, String name, InputStream in) throws IOException {
    byte[] bytes = in.readNBytes(250001);
    if (bytes.length > 250000
        || files.size() >= 500
        || files.values().stream().mapToInt(String::length).sum() + bytes.length > 5000000)
      throw new Problem("Select a smaller module (500 files, 250 KB per file, 5 MB total).");
    files.put(name, new String(bytes, StandardCharsets.UTF_8));
  }
}
