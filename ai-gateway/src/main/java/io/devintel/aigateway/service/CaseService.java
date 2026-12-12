package io.devintel.aigateway.service;

import io.devintel.aigateway.dto.CaseDtos.Batch;
import io.devintel.aigateway.dto.CaseDtos.Case;
import io.devintel.aigateway.dto.CaseFeedDto;
import io.devintel.aigateway.dto.RunbookAnswer;
import java.util.UUID;

public interface CaseService {
    CaseFeedDto list();
    Case ingest(UUID id, Batch batch);
    RunbookAnswer report(String id);
}
