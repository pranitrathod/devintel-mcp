package io.devintel.aigateway.lab;

import io.devintel.aigateway.lab.LabRun.*;
import io.devintel.aigateway.repository.CaseRepository;
import java.util.*;
import java.util.concurrent.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@Profile("!demo")
@ConditionalOnProperty(name="devintel.lab.enabled", havingValue="true")
public class LabService {
    private final Semaphore available = new Semaphore(1);
    private final CheckoutClient checkout;
    private final LabRunDao runs;
    private final LabInvestigation investigation;
    private final CaseRepository cases;

    public LabService(CheckoutClient checkout, LabRunDao runs, LabInvestigation investigation, CaseRepository cases) {
        this.checkout = checkout;
        this.runs = runs;
        this.investigation = investigation;
        this.cases = cases;
    }

    public LabRun run(UUID id, int burst) {
        if (burst < 1 || burst > 16) throw new IllegalArgumentException();
        if (!available.tryAcquire()) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
        try {
            LabRun result = runs.find(id).orElseGet(() -> measure(id, burst));
            if (result.burst() != burst) throw new ResponseStatusException(HttpStatus.CONFLICT);
            // A retry after a Redis outage republishes the same case without generating load.
            if (!result.incident().triggers().isEmpty()) cases.save(result.incident());
            return result;
        } finally {
            available.release();
        }
    }

    private LabRun measure(UUID id, int burst) {
        List<Measurement> measurements = new ArrayList<>();
        for (int i=0; i<3; i++) record(measurements, Phase.BASELINE, checkout.request());
        try (var workers = Executors.newVirtualThreadPerTaskExecutor()) {
            var requests = new ArrayList<Future<List<Hop>>>();
            for (int i=0; i<burst; i++) requests.add(workers.submit(checkout::request));
            for (var request : requests) record(measurements, Phase.BURST, request.get());
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
        } catch (ExecutionException error) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Lab unavailable", error.getCause());
        }
        for (int i=0; i<3; i++) record(measurements, Phase.RECOVERY, checkout.request());
        var result = new LabRun(id, burst, measurements, investigation.evaluate(id, measurements));
        runs.save(result);
        return result;
    }

    private void record(List<Measurement> measurements, Phase phase, List<Hop> hops) {
        hops.forEach(hop -> measurements.add(new Measurement(phase, hop)));
    }
}
