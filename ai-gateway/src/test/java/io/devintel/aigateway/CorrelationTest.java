package io.devintel.aigateway;

import io.devintel.aigateway.analysis.Correlation;
import io.devintel.aigateway.analysis.IncidentAnalyzer;
import io.devintel.aigateway.demo.Replay;

import static org.junit.jupiter.api.Assertions.*;
import static io.devintel.aigateway.dto.CaseDtos.*;
import static io.devintel.aigateway.dto.IncidentDtos.*;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class CorrelationTest {
    final Correlation engine=new Correlation(new IncidentAnalyzer());
    Event sample(int seconds,Kind kind,String message){
        return new Event(Instant.EPOCH.plusSeconds(seconds),kind,"db",message);
    }
    @Test void thresholdIncludesCallersAndTerminatesOnCycles(){
        var result=engine.evaluate("1",new Batch(List.of(sample(0,Kind.METRIC,"p95_ms=1000")),
            List.of(new Link("api","db"),new Link("db","api"),new Link("db","other"))),false);
        assertEquals(java.util.Set.of("api","db"),result.exposed());
        assertFalse(result.exposed().contains("other"));
    }
    @Test void sparseSignalsAndNormalLatencyDoNotTrigger(){
        var batch=new Batch(List.of(sample(0,Kind.METRIC,"pool utilization high"),
            sample(301,Kind.LOG,"HikariPool timeout"),sample(10,Kind.METRIC,"p95_ms=999")),null);
        assertEquals("NORMAL",engine.evaluate("x",batch,false).severity());
    }
    @Test void rejectsOverlongWindows(){
        assertThrows(IllegalArgumentException.class,()->engine.evaluate("1",new Batch(List.of(
            sample(0,Kind.LOG,"start"),sample(1801,Kind.LOG,"end")),null),false));
    }
    @Test void ordersTiesByOnsetAndExcludesFutureEvidence(){
        var replay=Replay.cases(engine);
        assertEquals("Kafka consumer backlog",replay.get(1).investigation().hypotheses().getFirst().cause());
        assertEquals("INC-1021",engine.related(replay.getFirst(),replay).getFirst());
        assertTrue(engine.related(replay.getLast(),replay).isEmpty());
    }
}
