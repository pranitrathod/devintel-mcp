package io.devintel.aigateway.controller;

import io.devintel.aigateway.dto.IncidentInvestigationRequest;
import io.devintel.aigateway.dto.IncidentDtos.Investigation;
import io.devintel.aigateway.service.IncidentService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ai/incidents")
public class IncidentController {
    private final IncidentService incidentService;

    public IncidentController(IncidentService incidentService) {
        this.incidentService = incidentService;
    }

    @PostMapping("/investigate")
    public Investigation investigate(@Valid @RequestBody IncidentInvestigationRequest request) {
        return incidentService.investigate(request.events());
    }
}
