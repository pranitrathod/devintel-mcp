package io.devintel.aigateway.demo;

import io.devintel.aigateway.analysis.Correlation;

import java.time.Instant;
import java.util.*;
import static io.devintel.aigateway.dto.CaseDtos.*;
import static io.devintel.aigateway.dto.IncidentDtos.*;
import static io.devintel.aigateway.dto.IncidentDtos.Kind.*;

/** Explicitly synthetic demo scenarios, not live production telemetry. */
public final class Replay {
    private Replay() {}

    public static List<Case> cases(Correlation engine){
        return List.of(
            scenario(engine,"INC-1042","2026-12-12T03:30:00Z","orders","postgres","Pool utilization 100%, pending connections 24",
                "HikariPool connection is not available",new int[]{85,76,95,71,120,99,105,160,190,350,290,540,780,690,1150,1460,1080,1610,1840,1420,1640,1270,1410,980,740,810,525,410,290,256}),
            scenario(engine,"INC-1038","2026-12-09T11:30:00Z","fulfillment","kafka","Consumer lag 8400 records",
                "Offset commit failed",new int[]{114,97,130,260,295,310,270,480,680,720,560,390,360,410,650,720,590,820,730,690,570,420,330,180}),
            scenario(engine,"INC-1021","2026-11-29T17:00:00Z","billing","postgres","Pool utilization 98%, pending connections 12",
                "Connection pool exhausted",new int[]{110,104,90,120,105,96,240,250,650,530,880,1170,1490,1230,950,620,340,210,175,120}));
    }
    private static Case scenario(Correlation engine,String id,String time,String service,String db,String metric,String log,int[] values){
        var start=Instant.parse(time);
        var events=new ArrayList<Event>();
        events.add(new Event(start.plusSeconds(150),DEPLOYMENT,service,"Release deployed · build "+id.substring(4)));
        events.add(new Event(start.plusSeconds(370),METRIC,service,metric));
        events.add(new Event(start.plusSeconds(395),LOG,service,log));
        events.add(new Event(start.plusSeconds(420),TRACE,"checkout","Upstream timeout calling "+service));
        events.add(new Event(start.plusSeconds(460),LOG,"gateway","Gateway timeout on POST /checkout"));
        for(int i=0;i<values.length;i++) events.add(new Event(start.plusSeconds(30L*i),METRIC,service,"p95_ms="+values[i]));
        return engine.evaluate(id,new Batch(events,List.of(new Link("gateway","checkout"),new Link("checkout",service),
            new Link(service,db),new Link("checkout","catalog"),new Link("catalog","redis"))),true);
    }
}
