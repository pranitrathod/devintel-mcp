package io.devintel.aigateway;

import java.util.List;
import io.devintel.aigateway.Correlation.Case;

record CaseFeedDto(boolean demo, List<View> cases) {
    record View(Case incident, List<String> related, List<Sensitivity> sensitivity) {}
    record Sensitivity(String omitted, String severity, int affected, String lead) {}
}
