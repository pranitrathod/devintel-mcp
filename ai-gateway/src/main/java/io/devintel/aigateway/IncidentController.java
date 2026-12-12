package io.devintel.aigateway;

import jakarta.validation.Valid;

import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ai/incidents")
class IncidentController {
    private final IncidentAnalyzer analyzer;
    IncidentController(IncidentAnalyzer analyzer) { this.analyzer = analyzer; }
    record Request(@jakarta.validation.constraints.NotEmpty(message = "At least one event is required")
                   @jakarta.validation.constraints.Size(max = 100, message = "At most 100 events are allowed")
                   List<@jakarta.validation.constraints.NotNull @Valid IncidentAnalyzer.Event> events) {}
    @PostMapping("/investigate")
    IncidentAnalyzer.Investigation investigate(@Valid @RequestBody Request request) {
        return analyzer.investigate(request.events());
    }
}
