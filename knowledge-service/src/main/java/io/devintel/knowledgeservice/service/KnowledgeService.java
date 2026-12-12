package io.devintel.knowledgeservice.service;

import java.util.List;
import java.util.UUID;
import io.devintel.knowledgeservice.dto.UploadDocumentRequest;
import io.devintel.knowledgeservice.dto.DocumentReceipt;
import io.devintel.knowledgeservice.dto.DocumentResponse;
import io.devintel.knowledgeservice.dto.SearchRequest;
import io.devintel.knowledgeservice.dto.SearchHitResponse;

public interface KnowledgeService {
    DocumentReceipt submit(UploadDocumentRequest upload);
    List<DocumentResponse> documents();
    void index(UUID id);
    List<SearchHitResponse> search(SearchRequest search);
}
