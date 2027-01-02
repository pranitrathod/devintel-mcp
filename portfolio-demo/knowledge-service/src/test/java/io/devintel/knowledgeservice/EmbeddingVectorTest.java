package io.devintel.knowledgeservice;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EmbeddingVectorTest {

    @Test
    void rejectsWrongDimension() {
        assertThrows(IllegalArgumentException.class,
                () -> EmbeddingVector.encode(new float[2]));
    }

    @Test
    void rejectsZeroVector() {
        assertThrows(IllegalArgumentException.class,
                () -> EmbeddingVector.encode(new float[768]));
    }

    @Test
    void rejectsNonFiniteVector() {
        float[] vector = new float[768];
        vector[0] = Float.NaN;
        assertThrows(IllegalArgumentException.class, () -> EmbeddingVector.encode(vector));
    }

    @Test
    void encodesValidVector() {
        float[] vector = new float[768];
        vector[0] = 0.5f;
        assertTrue(EmbeddingVector.encode(vector).startsWith("[0.5,"));
    }
}
