package io.devintel.aigateway.repository;

import io.devintel.aigateway.dto.CaseDtos.Case;
import java.util.List;

/** Redis case history, not a permanent audit log. */
public interface CaseRepository {
    void save(Case incident);
    List<Case> recent();
}
