package io.devintel.mcpserver;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PortfolioKnowledgeTest {

    private final PortfolioKnowledge knowledge = new PortfolioKnowledge();

    @Test
    void ranksConnectionPoolRunbookFirst() {
        assertEquals("RB-001", knowledge.search("HikariCP connection pool exhaustion").getFirst().documentId());
    }

    @Test
    void ranksKafkaLagRunbookFirst() {
        assertEquals("RB-002", knowledge.search("Kafka consumer group lag").getFirst().documentId());
    }

    @Test
    void abstainsWhenVocabularyDoesNotOverlap() {
        assertTrue(knowledge.search("zebra astronomy watermelon").isEmpty());
    }

    @Test
    void boundsQueryLength() {
        assertThrows(IllegalArgumentException.class, () -> knowledge.search("x".repeat(1001)));
    }
}
