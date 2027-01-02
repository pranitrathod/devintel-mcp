package io.devintel.aigateway.lab;

import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Profile;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@Profile("!demo")
@RestController
@RequestMapping("/api/ai/lab")
public class LabController {
    private final ObjectProvider<LabService> lab;

    public LabController(ObjectProvider<LabService> lab) {
        this.lab = lab;
    }

    @GetMapping("/enabled")
    public boolean enabled() {
        return lab.getIfAvailable() != null;
    }

    @PostMapping("/runs")
    public ResponseEntity<LabRun> run(@RequestHeader("Idempotency-Key") UUID id, @RequestParam int burst) {
        var service = lab.getIfAvailable();
        if (service == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.run(id, burst));
    }
}
