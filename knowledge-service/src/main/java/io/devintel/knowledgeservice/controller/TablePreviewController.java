package io.devintel.knowledgeservice.controller;

import io.devintel.knowledgeservice.dao.TablePreviewDao;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/knowledge/tables")
public class TablePreviewController {
    private final TablePreviewDao dao;
    private final String token;

    public TablePreviewController(TablePreviewDao dao, @Value("${devintel.token:}") String token) {
        this.dao = dao;
        this.token = token;
    }

    @GetMapping("/{table}")
    ResponseEntity<List<Map<String,Object>>> read(@PathVariable TablePreviewDao.Table table,
            @RequestParam int limit, @RequestHeader(value="Authorization", defaultValue="") String authorization) {
        if (token.length() < 24 || !MessageDigest.isEqual(("Bearer " + token).getBytes(StandardCharsets.UTF_8),
                authorization.getBytes(StandardCharsets.UTF_8))) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).cacheControl(CacheControl.noStore()).build();
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(dao.read(table, limit));
    }
}
