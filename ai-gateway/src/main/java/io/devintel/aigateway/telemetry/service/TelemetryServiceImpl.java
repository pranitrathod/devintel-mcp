package io.devintel.aigateway.telemetry.service;

import io.devintel.aigateway.telemetry.dao.TelemetryDao;
import io.devintel.aigateway.telemetry.dto.HealthWindowDto;
import io.devintel.aigateway.telemetry.dto.HealthWindowDto.*;
import io.devintel.aigateway.telemetry.model.RequestSample;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

@Service
public class TelemetryServiceImpl implements TelemetryService {
    private final TelemetryDao dao;

    public TelemetryServiceImpl(TelemetryDao dao) {
        this.dao = dao;
    }

    @Override
    public void record(RequestSample sample) {
        dao.append(sample);
    }

    @Override
    public HealthWindowDto window(int minutes) {
        if (minutes < 1 || minutes > 60) throw new IllegalArgumentException("Window must be 1–60 minutes.");
        Instant now = Instant.now();
        long start = now.minusSeconds(minutes * 60L).toEpochMilli();
        var samples = dao.since(start);
        var groups = samples.stream().collect(Collectors.groupingBy(RequestSample::operation, TreeMap::new, Collectors.toList()));
        var routes = groups.entrySet().stream().map(e -> summarize(e.getKey(), e.getValue())).toList();

        int width = minutes * 5000;
        int[] counts = new int[12];
        int[] errors = new int[12];
        for (var sample : samples) {
            int index = (int) Math.min(11, (sample.observedMs() - start) / width);
            counts[index]++;
            if (sample.status() >= 500) errors[index]++;
        }
        var buckets = new ArrayList<BucketDto>();
        for (int i = 0; i < counts.length; i++)
            buckets.add(new BucketDto(Instant.ofEpochMilli(start + (long) i * width), counts[i], errors[i]));
        return new HealthWindowDto(now, minutes, samples.size(), Arrays.stream(errors).sum(),
            p95(samples), routes, List.copyOf(buckets));
    }

    private RouteDto summarize(String operation, List<RequestSample> requests) {
        long rejected = requests.stream().filter(s -> s.status() >= 400 && s.status() < 500).count();
        long failures = requests.stream().filter(s -> s.status() >= 500).count();
        double latency = p95(requests);
        double errorRate = (double) failures / requests.size();
        String state = errorRate >= .05 || latency >= 1000 ? "Failing"
            : failures > 0 || latency >= 500 ? "Degraded"
            : rejected == requests.size() ? "Rejected" : "Healthy";
        return new RouteDto(operation, requests.size(), rejected, failures, latency, state,
            Instant.ofEpochMilli(requests.getLast().observedMs()));
    }

    private double p95(List<RequestSample> requests) {
        if (requests.isEmpty()) return 0;
        long[] times = requests.stream().mapToLong(RequestSample::elapsedUs).sorted().toArray();
        return times[(int) Math.ceil(.95 * times.length) - 1] / 1000.0;
    }
}
