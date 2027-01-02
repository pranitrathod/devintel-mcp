package io.devintel.mcpserver;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Exact, build-time repository metadata. Never guesses missing declarations. */
final class RepositoryCatalog {
    record JavaType(String name, String kind, String path, int line) {}

    static List<JavaType> load() {
        try (InputStream input = RepositoryCatalog.class.getResourceAsStream("/repository-types.tsv")) {
            if (input == null) throw new IllegalStateException("Repository catalog unavailable; build the portfolio image.");
            return read(input);
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not read repository catalog", ex);
        }
    }

    static List<JavaType> read(InputStream input) throws IOException {
        try (var reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            var types = new ArrayList<JavaType>();
            for (String row; (row = reader.readLine()) != null;) {
                if (row.isBlank()) continue;
                String[] fields = row.split("\\t", -1);
                if (fields.length != 4) throw new IOException("Malformed repository catalog");
                types.add(new JavaType(fields[0], fields[1], fields[2], Integer.parseInt(fields[3])));
            }
            if (types.isEmpty()) throw new IOException("Empty repository catalog");
            return List.copyOf(types);
        }
    }

    static boolean isInventoryQuestion(String query) {
        if (query == null) return false;
        String text = query.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", " ");
        return text.matches(".*\\b(class|classes|types)\\b.*") &&
                (text.matches(".*\\b(list|all)\\b.*") ||
                 (text.matches(".*\\b(which|what)\\b.*") && text.matches(".*\\b(used|exist|defined|declared|present|project|repository|codebase)\\b.*") && !text.matches(".*\\b(handles|handle|responsible|implements|calls|uses)\\b.*")));
    }
}
