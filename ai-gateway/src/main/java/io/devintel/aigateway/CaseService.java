package io.devintel.aigateway;

import java.util.Map;
import java.util.UUID;
import io.devintel.aigateway.Correlation.*;

interface CaseService {
    CaseFeedDto list();
    Case ingest(UUID id, Batch batch);
    Map<String, String> report(String id);
}
