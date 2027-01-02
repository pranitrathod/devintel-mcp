package devintel.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import org.springframework.core.io.ClassPathResource;

/** Resolve only our own bundled sources. An HTTP probe cannot see the remote stack. */
public record FailureSite(String file, String method, int line, String code) {
  private static final List<String> MONITOR = source("IncidentMonitor.java");
  private static final List<String> HTTP = source("HealthEndpoints.java");

  private static List<String> source(String file) {
    try {
      return new ClassPathResource("META-INF/devintel/src/main/java/devintel/service/" + file)
          .getContentAsString(StandardCharsets.UTF_8)
          .lines()
          .toList();
    } catch (IOException unavailable) {
      return List.of();
    }
  }

  static FailureSite fromException(Throwable exception) {
    return Arrays.stream(exception.getStackTrace())
        .filter(frame -> frame.getClassName().equals(IncidentMonitor.class.getName()))
        .findFirst()
        .map(
            frame -> {
              int line = frame.getLineNumber();
              String code = line > 0 && line <= MONITOR.size() ? MONITOR.get(line - 1).strip() : "";
              return new FailureSite(frame.getFileName(), frame.getMethodName(), line, code);
            })
        .orElse(null);
  }

  // A rejected business rule has no exception stack. Match its exact condition in this build.
  static FailureSite rule(String method, String condition) {
    return locate(MONITOR, "IncidentMonitor.java", method, condition);
  }

  static FailureSite probe() {
    return locate(HTTP, "HealthEndpoints.java", "probe", "int status = client.send(");
  }

  private static FailureSite locate(
      List<String> source, String file, String method, String fragment) {
    int match = -1;
    for (int i = 0; i < source.size(); i++) {
      String text = source.get(i).strip();
      if (text.startsWith(fragment)) {
        if (match != -1) return null;
        match = i;
      }
    }
    return match < 0 ? null : new FailureSite(file, method, match + 1, source.get(match).strip());
  }

  public String location() {
    return file + (line > 0 ? ":" + line : "") + " · " + method + "()";
  }
}
