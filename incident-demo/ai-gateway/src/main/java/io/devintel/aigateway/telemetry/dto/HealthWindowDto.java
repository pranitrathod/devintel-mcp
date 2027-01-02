package io.devintel.aigateway.telemetry.dto;

import java.time.Instant;
import java.util.List;

public record HealthWindowDto(Instant measuredAt, int minutes, int requests, long failures,
                              double p95Ms, List<RouteDto> routes, List<BucketDto> buckets) {
    public record RouteDto(String operation, int requests, long rejected, long failures,
                           double p95Ms, String state, Instant lastSeen) {}
    public record BucketDto(Instant start, int requests, long failures) {}
}
