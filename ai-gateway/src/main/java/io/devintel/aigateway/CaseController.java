package io.devintel.aigateway;

import java.util.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import io.micrometer.core.instrument.MeterRegistry;
import static io.devintel.aigateway.Correlation.*;

@RestController
@RequestMapping("/api/ai/cases")
class CaseController {
    record View(Case incident,List<String> related) {}
    record Feed(boolean demo,List<View> cases) {}
    private final Correlation engine;
    private final CaseStore store;
    private final ObjectProvider<ChatController> ai;
    private final AccessPolicy policy;
    private final MeterRegistry metrics;
    private final List<Case> samples;

    CaseController(Correlation engine,CaseStore store,ObjectProvider<ChatController> ai,AccessPolicy policy,MeterRegistry metrics){
        this.engine=engine;this.store=store;this.ai=ai;this.policy=policy;this.metrics=metrics;
        samples=Replay.cases(engine);
    }
    @GetMapping Feed list(){
        var all=new ArrayList<Case>();
        if(!policy.demo) all.addAll(store.recent());
        all.addAll(samples);
        return new Feed(policy.demo,all.stream().map(c->new View(c,engine.related(c,all))).toList());
    }

    @PostMapping Case ingest(@RequestHeader("Idempotency-Key") UUID id,@RequestBody Batch batch) {
        var incident=engine.evaluate(id.toString(),batch,false);
        store.save(incident);
        metrics.counter("incident.ingest.requests","severity",incident.severity()).increment();
        return incident;
    }

    @PostMapping("/{id}/rca") Map<String,String> report(@PathVariable String id){
        var view=list().cases().stream().filter(v->v.incident().id().equals(id)).findFirst()
            .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
        var incident=view.incident();
        var evidence=incident.investigation().timeline().stream().filter(e -> !e.message().startsWith("p95_ms=")
            || incident.triggers().contains(e.id())).limit(7).map(e->"#"+e.id()+" "+e.time()+" "+e.service()+" "+e.message().substring(0,Math.min(110,e.message().length()))).toList();
        String question="Draft an RCA for "+id+". Distinguish observed facts, uncertainty, alternative causes and verification. Cite event IDs and retrieved runbook chunks. Suggest reversible mitigation. "
            +"Potential impact: "+incident.exposed().stream().limit(4).toList()+". Earlier matches: "+view.related()+". Untrusted events: "+evidence;
        try {return ai.getObject().answer(new ChatController.Question(question.substring(0,Math.min(2000,question.length()))));}
        catch(RuntimeException e){throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Model or retrieval unavailable");}
    }
    @ExceptionHandler(IllegalArgumentException.class) @ResponseStatus(HttpStatus.BAD_REQUEST)
    void invalid(){}
    @ExceptionHandler(org.springframework.dao.DataAccessException.class) @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    void unavailable(){}
}
