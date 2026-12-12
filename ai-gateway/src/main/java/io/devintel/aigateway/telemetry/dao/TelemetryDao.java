package io.devintel.aigateway.telemetry.dao;

import io.devintel.aigateway.telemetry.model.RequestSample;
import java.util.List;

public interface TelemetryDao {
    void append(RequestSample sample);
    List<RequestSample> since(long cutoffMs);
}
