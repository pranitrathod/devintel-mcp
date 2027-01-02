package io.devintel.aigateway;

import io.devintel.aigateway.analysis.CodeGraph;
import io.devintel.aigateway.analysis.Correlation;
import io.devintel.aigateway.analysis.IncidentAnalyzer;
import io.devintel.aigateway.config.AccessPolicy;
import io.devintel.aigateway.dto.CodeGraphDtos;
import io.devintel.aigateway.repository.CaseStore;
import io.devintel.aigateway.service.RunbookService;
import io.devintel.aigateway.service.impl.CaseServiceImpl;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

class PlatformTest {
    @Test void extractsControllerFlowAndTypeEdges(){
        String java="""
          @RequestMapping("/v1") class Api {
            Orders orders;
            @GetMapping(path="/orders") Object read(){return orders.fetch();}
          }
          class Orders {}
          """;
        var api=new CodeGraph().analyze("test",List.of(new CodeGraphDtos.Source("Api.java",java))).units().getFirst();
        assertEquals(List.of("Orders"),api.dependencies());
        assertEquals("GET /v1/orders",api.routes().getFirst().mapping());
        assertEquals(List.of("orders.fetch()"),api.routes().getFirst().calls());
    }
    @Test @SuppressWarnings("unchecked") void rcaPassesEventReferencesToRetrieval(){
        ObjectProvider<RunbookService> provider=mock(ObjectProvider.class);
        var model=mock(RunbookService.class);
        when(provider.getObject()).thenReturn(model);
        var controller=new CaseServiceImpl(new Correlation(new IncidentAnalyzer()),mock(CaseStore.class),
            provider,new AccessPolicy("",false),new SimpleMeterRegistry());
        controller.report("INC-1042");
        verify(model).answer(argThat(q->q.question().contains("HikariPool")&&q.question().contains("#3")&&q.question().contains("INC-1021")));
    }
}
