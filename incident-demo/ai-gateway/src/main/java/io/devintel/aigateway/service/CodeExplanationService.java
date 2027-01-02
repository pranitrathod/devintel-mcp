package io.devintel.aigateway.service;

import io.devintel.aigateway.dto.CodeExplanationRequest;
import io.devintel.aigateway.dto.CodeExplanationResponse;
public interface CodeExplanationService {
    CodeExplanationResponse explain(CodeExplanationRequest request);
}
