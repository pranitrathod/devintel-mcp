package io.devintel.knowledgeservice;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class ChunkerTest {
    @Test void overlappingChunks() { assertEquals(java.util.List.of("abcd","cdef","efgh"),Chunker.split("abcdefgh",4,2)); }
    @Test void invalidOverlap() { assertThrows(IllegalArgumentException.class,()->Chunker.split("abc",3,3)); }
    @Test void blankText() { assertTrue(Chunker.split("   ",4,1).isEmpty()); }
}