package io.devintel.aigateway.service;

import io.devintel.aigateway.dto.CodeGraphDtos.Graph;
public interface RepositoryService {
    Graph snapshot();
    Graph ingest(String repository);
}
