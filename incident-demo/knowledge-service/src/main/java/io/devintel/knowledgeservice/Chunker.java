package io.devintel.knowledgeservice;

import java.util.ArrayList;
import java.util.List;

/** Deterministic character-based chunking with overlap to preserve nearby context. */
public final class Chunker {
    private Chunker() {}

    public static List<String> split(String text, int size, int overlap) {
        if (size <= 0 || overlap < 0 || overlap >= size) {
            throw new IllegalArgumentException("Invalid chunk settings");
        }

        int step = size - overlap;
        List<String> chunks = new ArrayList<>();
        for (int start = 0; start < text.length(); start += step) {
            int end = Math.min(start + size, text.length());
            String chunk = text.substring(start, end).strip();

            if (!chunk.isEmpty()) {
                chunks.add(chunk);
            }
            if (end == text.length()) {
                break;
            }
        }
        return List.copyOf(chunks);
    }
}
