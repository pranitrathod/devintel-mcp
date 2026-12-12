package io.devintel.aigateway.dto;

import java.util.List;
import io.devintel.aigateway.dto.CaseDtos.Case;

public record CaseFeedDto(boolean demo, List<View> cases) {
    public record View(Case incident, List<String> related, List<Sensitivity> sensitivity) {}
    public record Sensitivity(String omitted, String severity, int affected, String lead) {}
}
