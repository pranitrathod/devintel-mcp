package io.devintel.aigateway.telemetry.web;

import io.devintel.aigateway.telemetry.dto.HealthWindowDto;
import io.devintel.aigateway.telemetry.service.TelemetryService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ai/telemetry")
public class TelemetryController {
    private final TelemetryService service;

    public TelemetryController(TelemetryService service) {
        this.service = service;
    }

    @GetMapping("/live")
    public HealthWindowDto live(@RequestParam(defaultValue = "15") @jakarta.validation.constraints.Min(1) @jakarta.validation.constraints.Max(60) int minutes) {
        return service.window(minutes);
    }
}
