package io.devintel.lab;

import io.micrometer.tracing.Tracer;
import java.util.List;
import java.util.concurrent.Semaphore;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Profile("inventory")
@RestController
class InventoryController {
    private final Semaphore slots = new Semaphore(2);
    private final Tracer tracer;

    InventoryController(Tracer tracer) {
        this.tracer = tracer;
    }

    @GetMapping("/stock")
    ResponseEntity<Lookup> stock() throws InterruptedException {
        long start = System.nanoTime();
        if (!slots.tryAcquire()) {
            return new Lookup(0, List.of()).finish(tracer, "inventory", start, 503, "capacity_rejected");
        }
        try {
            // Synthetic stock lookup cost. No forced errors or persistent fault switches.
            Thread.sleep(200);
            return new Lookup(1, List.of()).finish(tracer, "inventory", start, 200, "available");
        } finally {
            slots.release();
        }
    }
}
