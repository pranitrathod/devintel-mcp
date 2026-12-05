package io.devintel.knowledgeservice;

import java.util.Arrays;

final class EmbeddingVector {

    private static final int DIMENSIONS = 768;

    private EmbeddingVector() {}

    static String encode(float[] values) {
        if (values == null || values.length != DIMENSIONS) {
            throw new IllegalArgumentException("Expected 768 embedding dimensions.");
        }
        double norm = 0;
        for (float value : values) {
            if (!Float.isFinite(value)) {
                throw new IllegalArgumentException("Embedding contains non-finite values.");
            }
            norm += (double) value * value;
        }
        if (norm == 0) {
            throw new IllegalArgumentException("Zero vectors cannot be used for cosine search.");
        }
        return Arrays.toString(values);
    }
}
