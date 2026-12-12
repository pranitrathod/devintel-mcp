package devintel.controller;

import devintel.dto.request.Question;
import devintel.dto.response.Answer;
import devintel.entity.SourceUnit;
import devintel.service.SourceService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/source")
public class SourceController {
  private final SourceService service;

  public SourceController(SourceService service) {
    this.service = service;
  }

  public record ImportRequest(@NotBlank @Size(max = 1000) String path) {}

  @PostMapping("/import")
  public Map<String, Integer> index(@Valid @RequestBody ImportRequest request) {
    return Map.of("declarations", service.index(request.path()));
  }

  @PostMapping("/search")
  public List<SourceUnit> search(@Valid @RequestBody Question q) {
    return service.search(q.question());
  }

  @PostMapping("/ask")
  public Answer ask(@Valid @RequestBody Question q) {
    return service.answer(q.question());
  }
}
