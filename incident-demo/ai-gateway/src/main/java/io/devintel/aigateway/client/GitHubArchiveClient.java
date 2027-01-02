package io.devintel.aigateway.client;

import io.devintel.aigateway.dto.CodeGraphDtos.Source;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipInputStream;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Downloads public Java sources only. Never extracts files to disk or executes repository code. */
@Component
public class GitHubArchiveClient {
    private static final int MAX_ARCHIVE_BYTES = 5_000_000;
    private static final int MAX_EXPANDED_BYTES = 16_000_000;
    private static final int MAX_ENTRY_BYTES = 1_000_000;
    private static final int MAX_ENTRIES = 4_000;
    private static final int MAX_JAVA_FILES = 150;
    private static final int MAX_SOURCE_BYTES = 150_000;

    public List<Source> fetch(String repository) {
        if (repository == null || !repository.matches("[A-Za-z0-9_-]{1,39}/[A-Za-z0-9_-][A-Za-z0-9_.-]{0,99}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use owner/repository");
        }
        try {
            byte[] archive = download(repository);
            try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(archive))) {
                return readJavaSources(zip);
            }
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "GitHub archive unavailable", exception);
        }
    }

    private byte[] download(String repository) throws IOException {
        URI url = URI.create("https://codeload.github.com/" + repository + "/zip/HEAD");
        HttpURLConnection connection = (HttpURLConnection) url.toURL().openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(10000);
        try {
            if (connection.getResponseCode() != 200) {
                throw new IOException("GitHub archive request failed");
            }
            try (var stream = connection.getInputStream()) {
                byte[] bytes = stream.readNBytes(MAX_ARCHIVE_BYTES + 1);
                if (bytes.length > MAX_ARCHIVE_BYTES) {
                    throw tooLarge();
                }
                return bytes;
            }
        } finally {
            connection.disconnect();
        }
    }

    public List<Source> readJavaSources(ZipInputStream zip) throws IOException {
        List<Source> files = new ArrayList<>();
        int remaining = MAX_EXPANDED_BYTES;
        int entries = 0;
        for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
            if (++entries > MAX_ENTRIES) {
                throw tooLarge();
            }
            byte[] content = zip.readNBytes(Math.min(remaining, MAX_ENTRY_BYTES) + 1);
            remaining -= content.length;
            if (remaining < 0 || content.length > MAX_ENTRY_BYTES) {
                throw tooLarge();
            }
            String name = entry.getName();
            if (!name.endsWith(".java") || name.contains("/src/test/")) {
                continue;
            }
            if (files.size() >= MAX_JAVA_FILES || content.length > MAX_SOURCE_BYTES) {
                throw tooLarge();
            }
            files.add(new Source(name.substring(name.indexOf('/') + 1),
                new String(content, StandardCharsets.UTF_8)));
        }
        return files;
    }

    private ResponseStatusException tooLarge() {
        return new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE);
    }
}
