package devintel.controller;

import devintel.service.IncidentMonitor;
import devintel.service.IncidentMonitor.Snapshot;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/incidents")
public class IncidentController {
  private final IncidentMonitor monitor;

  public IncidentController(IncidentMonitor monitor) {
    this.monitor = monitor;
  }

  @GetMapping
  public Snapshot status() {
    return monitor.snapshot();
  }

  @PostMapping("/reproduce")
  public Snapshot reproduce() {
    return monitor.run(true);
  }

  @PostMapping("/recover")
  public Snapshot recover() {
    return monitor.run(false);
  }
}
