package io.devintel.aigateway;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/ai/incidents")
class IncidentController {
    private final IncidentAnalyzer analyzer;
    IncidentController(IncidentAnalyzer analyzer) { this.analyzer = analyzer; }
    record Request(List<IncidentAnalyzer.Event> events) {}
    @PostMapping("/investigate")
    IncidentAnalyzer.Investigation investigate(@RequestBody Request request) {
        try { return analyzer.investigate(request.events()); }
        catch (IllegalArgumentException e) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage()); }
    }
}
