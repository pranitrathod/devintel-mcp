package io.devintel.aigateway;

import java.util.*;
import java.time.*;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import static io.devintel.aigateway.IncidentAnalyzer.*;

@Service
class Correlation {
    record Link(@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Pattern(regexp="[a-zA-Z0-9_.-]{1,64}") String caller,
                @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Pattern(regexp="[a-zA-Z0-9_.-]{1,64}") String target) {}
    record Sample(Instant time,double millis) {}
    record Batch(@jakarta.validation.constraints.NotEmpty @jakarta.validation.constraints.Size(max=100)
                 List<@jakarta.validation.constraints.NotNull @jakarta.validation.Valid Event> events,
                 @jakarta.validation.constraints.Size(max=30) List<@jakarta.validation.constraints.NotNull @jakarta.validation.Valid Link> links) {}
    record Case(String id,boolean synthetic,Investigation investigation,List<Link> links,List<Sample> latency,
                Set<String> exposed,List<Integer> triggers,String severity) {}
    private final IncidentAnalyzer analyzer;
    private static final Pattern LATENCY=Pattern.compile("p95_ms=(\\d{1,7}(?:\\.\\d{1,3})?)");
    Correlation(IncidentAnalyzer analyzer){this.analyzer=analyzer;}

    Case evaluate(String key,Batch batch,boolean synthetic) {
        if (batch == null) throw new IllegalArgumentException("Incident batch required");
        var result=analyzer.investigate(batch.events());
        List<Link> links=batch.links()==null?List.of():batch.links();
        if(links.size()>30 || links.stream().anyMatch(l -> l==null || invalid(l.caller()) || invalid(l.target())))
            throw new IllegalArgumentException("Invalid service graph");
        var events=result.timeline();
        if(Duration.between(events.getFirst().time(),events.getLast().time()).compareTo(Duration.ofMinutes(30))>0)
            throw new IllegalArgumentException("Limit each correlation window to 30 minutes");
        var triggers=new LinkedHashSet<Integer>();
        var samples=new ArrayList<Sample>();
        var exposed=new TreeSet<String>();
        var recent=new HashMap<String,Deque<Evidence>>();
        for(var e:events) {
            if(e.kind()==Kind.METRIC) {
                var match=LATENCY.matcher(e.message());
                if(match.matches()) {
                    double ms=Double.parseDouble(match.group(1));
                    samples.add(new Sample(e.time(),ms));
                    if(ms>=1000) triggers.add(e.id());
                }
            }
            if(e.kind()!=Kind.DEPLOYMENT && result.hypotheses().stream().anyMatch(h -> h.evidenceIds().contains(e.id()))) {
                var window=recent.computeIfAbsent(e.service(),s->new ArrayDeque<>());
                while(!window.isEmpty() && window.peek().time().isBefore(e.time().minusSeconds(300))) window.remove();
                window.add(e);
                if(window.stream().map(Evidence::kind).distinct().count()>=2) window.forEach(x->triggers.add(x.id()));
            }
        }
        events.stream().filter(e->triggers.contains(e.id())).map(Evidence::service).forEach(exposed::add);
        int before;
        do {
            before=exposed.size();
            for(Link link:links) if(exposed.contains(link.target())) exposed.add(link.caller());
        } while(exposed.size()>before);
        String severity=triggers.isEmpty()?"NORMAL":exposed.size()>=3?"SEV 1":"SEV 2";
        return new Case(key,synthetic,result,links,samples,exposed,List.copyOf(triggers),severity);
    }
    private boolean invalid(String s){return s==null||!s.matches("[a-zA-Z0-9_.-]{1,64}");}

    List<String> related(Case current,List<Case> history) {
        var causes=current.investigation().hypotheses().stream().map(Hypothesis::cause).toList();
        return history.stream().filter(c->c.synthetic()==current.synthetic() && !c.id().equals(current.id()))
            .filter(c->c.investigation().timeline().getLast().time().isBefore(current.investigation().timeline().getFirst().time()))
            .filter(c->c.investigation().hypotheses().stream().anyMatch(h->causes.contains(h.cause())))
            .sorted(Comparator.comparingInt((Case c)->(int)c.investigation().hypotheses().stream().filter(h->causes.contains(h.cause())).count()).reversed())
            .limit(3).map(Case::id).toList();
    }
}
