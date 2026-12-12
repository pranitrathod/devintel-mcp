package io.devintel.aigateway.telemetry.service;

import io.devintel.aigateway.telemetry.dto.HealthWindowDto;
import io.devintel.aigateway.telemetry.model.RequestSample;

public interface TelemetryService {
    void record(RequestSample sample);
    HealthWindowDto window(int minutes);
}
