package io.devintel.aigateway;

import io.devintel.aigateway.analysis.CodeGraph;
import io.devintel.aigateway.dto.CodeGraphDtos;


import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class JavaEvidenceTest {
    @Test void followsInjectedFieldsAndSeparatesEndpointWritesFromReads(){
        var graph=new CodeGraph().analyze("example",List.of(new CodeGraphDtos.Source("Test.java","""
            class Api { Service service; @GetMapping("/a") void read(){service.load();} }
            class Service {
                JdbcTemplate db;
                void load(){db.query("SELECT * FROM orders o JOIN lines l ON l.id=o.id",mapper);}
                void save(){db.update("insert into audit values(?)",data);}
            }
            """)));
        assertEquals(List.of("Service.load"),graph.evidence().getFirst().invokes());
        assertEquals(List.of("orders","lines"),graph.evidence().get(1).data().stream().map(CodeGraphDtos.Access::target).toList());
        assertEquals("INSERT",graph.evidence().getLast().data().getFirst().operation());
    }
    @Test void distinguishesNativeJpqlAndProcedure(){
        var graph=new CodeGraph().analyze("example",List.of(new CodeGraphDtos.Source("Test.java","""
            @Table(name="orders",schema="app") class Order {}
            interface Repo extends JpaRepository<Order,Long> {
                @Query("select o from Order o") Object load();
                @Query(value="select * from order_events",nativeQuery=true) Object events();
                @Procedure("refresh_orders") void refresh();
            }
            class Service { Repo repo; void save(){repo.save(order);} }
            """)));
        assertEquals(List.of("app.orders","app.orders","order_events","refresh_orders","app.orders"),
            graph.evidence().stream().flatMap(f->f.data().stream()).map(CodeGraphDtos.Access::target).toList());
    }
    @Test void followsOnlyUniqueImplementations() {
        var graph = new CodeGraph().analyze("test", List.of(new CodeGraphDtos.Source("Source.java", """
            interface Service { void execute(); }
            class ServiceImpl implements Service { public void execute(){} }
            class Api { Service service; void call(){service.execute();} }
            """)));
        assertEquals(List.of("Service", "ServiceImpl"), graph.units().getLast().dependencies());
        assertEquals(List.of("ServiceImpl.execute"), graph.evidence().getLast().invokes());
    }
}
