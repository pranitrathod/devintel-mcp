package io.devintel.aigateway.dto;

import java.util.List;

public record CodeExplanationResponse(String answer, List<String> retrieved) {}
