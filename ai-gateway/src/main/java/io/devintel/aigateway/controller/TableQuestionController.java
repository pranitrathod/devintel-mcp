package io.devintel.aigateway.controller;

import io.devintel.aigateway.dto.*;
import io.devintel.aigateway.service.TableQuestionService;
import jakarta.validation.Valid;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ai/tables")
public class TableQuestionController {
    private final TableQuestionService tables;

    public TableQuestionController(TableQuestionService tables) {
        this.tables = tables;
    }

    @PostMapping("/ask")
    ResponseEntity<TableAnswer> ask(@Valid @RequestBody RunbookQuestion request,
            @RequestHeader(value = "Authorization", defaultValue = "") String authorization) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .body(tables.answer(request.question(), authorization));
    }
}
