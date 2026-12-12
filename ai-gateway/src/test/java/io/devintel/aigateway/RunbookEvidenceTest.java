package io.devintel.aigateway;

import io.devintel.aigateway.client.RunbookEvidence;


import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RunbookEvidenceTest {
    @Test void checksChunkIdentityAcrossMcpTextEnvelope() throws Exception {
        UUID id=UUID.randomUUID();
        var mapper=new ObjectMapper();
        String hits=mapper.writeValueAsString(List.of(new RunbookEvidence.Hit(id,2,"Title","Inspect leaks",0.7)));
        var result=RunbookEvidence.parse(mapper.writeValueAsString(List.of(Map.of("text",hits))));
        assertTrue(result.sources().contains("Inspect leaks"));
        assertTrue(result.audit("["+id+"#2]").startsWith("Parsed"));
        assertTrue(result.audit("["+id+"#1]").startsWith("Unrecognized"));
        assertTrue(result.audit("unchecked").startsWith("No verifiable"));
    }
    @Test void emptyOrMalformedToolResultsCannotSupplySources(){
        assertTrue(RunbookEvidence.parse("[]").hits().isEmpty());
        assertThrows(IllegalArgumentException.class,()->RunbookEvidence.parse("not JSON"));
    }
}
