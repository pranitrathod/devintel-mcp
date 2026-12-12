package io.devintel.knowledgeservice;

import java.util.List;
import java.util.UUID;
import io.devintel.knowledgeservice.dto.KnowledgeDto.*;

public interface KnowledgeService {
    Receipt submit(Upload upload);
    List<Document> documents();
    void index(UUID id);
    List<Hit> search(Search search);
}
