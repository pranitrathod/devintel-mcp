package devintel.util;

import devintel.exception.Problem;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Duration;
import java.util.*;
import java.util.regex.Pattern;
import java.util.zip.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Collect text without executing imported code or extracting files to disk. */
@Component
public class ProjectReader {
  private final Path root;
  private static final Set<String> EXCLUDED =
      Set.of(
          ".git",
          ".ssh",
          ".aws",
          ".gnupg",
          ".kube",
          ".config",
          ".svn",
          ".hg",
          ".idea",
          ".gradle",
          "target",
          "build",
          "out",
          "dist",
          "vendor",
          "node_modules",
          "coverage",
          "__pycache__",
          "venv",
          ".venv",
          ".next",
          ".runtime");
  private static final Pattern EXCLUDED_FILE =
      Pattern.compile(
          "(?i)(?:\\.env.*|.*(?:credentials?|secrets?|passwords?|private[_-]?key).*|.*\\.(?:pem|key|der|pfx|jks|p12|keystore|lock|map|log|class|jar|zip|war|gz|7z|tar|rar|png|jpe?g|gif|webp|bmp|ico|pdf|mp[34]|mov|woff2?|ttf|exe|dll|so|bin|db|sqlite)|.*\\.min\\.(?:css|js)|package-lock.json|id_(rsa|ed25519)|\\..*)");
  private static final Pattern GITHUB =
      Pattern.compile(
          "(?i)^(?:https?://)?(?:www\\.)?github\\.com/([a-z0-9_-]+)/([a-z0-9_.-]+)(?:/tree/([a-z0-9_.-]+)(?:/([^?#]*))?)?/?(?:[?#].*)?$");

  public ProjectReader(@Value("${devintel.source-root}") String root) {
    this.root = Path.of(root);
  }

  public record Sources(Map<String, String> files, int skipped) {}

  public Map<String, String> load(String path) {
    return read(path).files();
  }

  public Sources read(String path) {
    String value = path.strip().replaceFirst("(?i)^git@github\\.com:", "https://github.com/");
    var match = GITHUB.matcher(value);
    if (match.matches()) {
      String repo = match.group(2).replaceFirst("(?i)\\.git$", "");
      String branch = Objects.requireNonNullElse(match.group(3), "HEAD");
      String subdir = Objects.requireNonNullElse(match.group(4), "").replaceAll("/+$", "");
      if (repo.isBlank()
          || repo.equals(".")
          || repo.equals("..")
          || branch.equals(".")
          || branch.equals("..")) throw new Problem("Invalid GitHub repository or branch.");
      return github(match.group(1) + "/" + repo, branch, subdir);
    }
    if (value.contains("://") || value.startsWith("github.com/"))
      throw new Problem(
          "Paste a GitHub repository URL or a /tree/branch/folder link. For other hosts, upload a"
              + " ZIP.");
    var collector = new Collector();
    try {
      Path base = root.toRealPath();
      Path project = base.resolve(value).toRealPath();
      if (!project.startsWith(base) || !Files.isDirectory(project))
        throw new Problem("Choose a directory inside SOURCE_ROOT or upload a project ZIP.");
      Files.walkFileTree(
          project,
          Set.of(),
          40,
          new SimpleFileVisitor<Path>() {
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
              return !dir.equals(project)
                      && EXCLUDED.contains(dir.getFileName().toString().toLowerCase(Locale.ROOT))
                  ? FileVisitResult.SKIP_SUBTREE
                  : FileVisitResult.CONTINUE;
            }

            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs)
                throws IOException {
              String name = project.relativize(file).toString().replace('\\', '/');
              if (attrs.isRegularFile() && accepted(name)) {
                if (attrs.size() > MAX_FILE) collector.skipped++;
                else
                  try (var in = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
                    collector.add(name, in.readNBytes(MAX_FILE + 1));
                  }
              }
              return FileVisitResult.CONTINUE;
            }
          });
    } catch (IOException | InvalidPathException e) {
      throw new Problem(
          "Cannot read this folder. Check SOURCE_ROOT and folder permissions or upload a ZIP.");
    }
    return collector.finish();
  }

  private Sources github(String repository, String branch, String subdir) {
    var request =
        HttpRequest.newBuilder(
                URI.create("https://codeload.github.com/" + repository + "/zip/" + branch))
            .timeout(Duration.ofSeconds(45));
    String token = System.getenv("GITHUB_READ_TOKEN");
    if (token != null && !token.isBlank())
      request.header("Authorization", "Bearer " + token.strip());
    try (var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(12)).build()) {
      var response = client.send(request.build(), HttpResponse.BodyHandlers.ofInputStream());
      try (var input = response.body()) {
        if (response.statusCode() != 200)
          throw new Problem(
              "GitHub returned HTTP "
                  + response.statusCode()
                  + ". Check the repository, branch and read access, or upload a ZIP.");
        return archive(input, subdir, true);
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new Problem("Download interrupted. Retry or upload a ZIP.");
    } catch (IOException e) {
      throw new Problem(
          "Cannot download from codeload.github.com. Check network access or use GitHub → Code →"
              + " Download ZIP and upload it here.");
    }
  }

  public Sources archive(InputStream input) {
    return archive(input, "", false);
  }

  private Sources archive(InputStream input, String subdir, boolean github) {
    var collector = new Collector();
    long total = 0;
    int entries = 0;
    byte[] buffer = new byte[16384];
    try (var zip = new ZipInputStream(input)) {
      for (ZipEntry entry; (entry = zip.getNextEntry()) != null; ) {
        if (++entries > 30000)
          throw new Problem("Too many archive entries. Upload a smaller folder.");
        String name = entry.getName().replace('\\', '/');
        if (github) name = name.substring(name.indexOf('/') + 1);
        boolean keep =
            !entry.isDirectory()
                && (subdir.isEmpty() || name.startsWith(subdir + "/"))
                && accepted(name);
        var bytes = new ByteArrayOutputStream();
        int length = 0;
        for (int n; (n = zip.read(buffer)) != -1; ) {
          total += n;
          if (total > 150_000_000)
            throw new Problem(
                "ZIP expands beyond 150 MB. Import a local module or upload a smaller ZIP.");
          length += n;
          if (keep && length <= MAX_FILE) bytes.write(buffer, 0, n);
        }
        if (keep) {
          if (length > MAX_FILE) collector.skipped++;
          else collector.add(name, bytes.toByteArray());
        }
      }
    } catch (IOException | IllegalArgumentException e) {
      throw new Problem("Unreadable ZIP. Use a complete, unencrypted UTF-8 ZIP archive.");
    }
    if (entries == 0) throw new Problem("No ZIP entries found. Select a project ZIP archive.");
    return collector.finish();
  }

  private static boolean accepted(String name) {
    if (name.isBlank()
        || name.length() > 950
        || name.startsWith("/")
        || name.contains(":")
        || name.chars().anyMatch(Character::isISOControl)) return false;
    String[] parts = name.toLowerCase(Locale.ROOT).split("/");
    for (String part : parts) if (part.equals("..") || EXCLUDED.contains(part)) return false;
    return !EXCLUDED_FILE.matcher(parts[parts.length - 1]).matches();
  }

  private static final int MAX_FILE = 1_000_000;

  private static class Collector {
    final Map<String, String> files = new LinkedHashMap<>();
    int size, skipped;

    void add(String name, byte[] bytes) {
      if (bytes.length > MAX_FILE) {
        skipped++;
        return;
      }
      String body = new String(bytes, StandardCharsets.UTF_8).replaceFirst("^\\uFEFF", "");
      if (body.isBlank() || body.indexOf(0) >= 0 || body.contains("\uFFFD")) {
        skipped++;
        return;
      }
      if (files.size() >= 1500 || (size += bytes.length) > 12_000_000)
        throw new Problem(
            "Project exceeds 1,500 text files or 12 MB. Choose a subfolder or upload a smaller"
                + " ZIP.");
      if (files.putIfAbsent(name, body) != null)
        throw new Problem("Duplicate file paths in archive. Check the ZIP.");
    }

    Sources finish() {
      if (files.isEmpty())
        throw new Problem(
            "No usable text files found. Check the selected folder, UTF-8 encoding and 1 MB file"
                + " limit.");
      return new Sources(files, skipped);
    }
  }
}
