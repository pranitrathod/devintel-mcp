package io.devintel.aigateway.service;

import io.devintel.aigateway.dto.RunbookQuestion;
import io.devintel.aigateway.dto.RunbookAnswer;
public interface RunbookService {
    RunbookAnswer answer(RunbookQuestion request);
}
