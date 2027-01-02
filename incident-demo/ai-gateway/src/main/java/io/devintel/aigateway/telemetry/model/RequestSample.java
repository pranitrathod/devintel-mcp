package io.devintel.aigateway.telemetry.model;

public record RequestSample(long observedMs, String operation, int status, long elapsedUs) {}
