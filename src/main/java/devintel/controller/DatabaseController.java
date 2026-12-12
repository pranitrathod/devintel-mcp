package devintel.controller;

import devintel.dao.AssetDao;
import devintel.dto.request.Question;
import devintel.dto.response.*;
import devintel.service.SqlService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class DatabaseController {
  private final SqlService service;
  private final AssetDao dao;

  public DatabaseController(SqlService service, AssetDao dao) {
    this.service = service;
    this.dao = dao;
  }

  @GetMapping("/schema")
  public Catalog schema() {
    return dao.discover();
  }

  @PostMapping("/query")
  public QueryResult query(@Valid @RequestBody Question request) {
    return service.query(request.question());
  }
}
