package devintel.controller;

import devintel.dto.request.Question;
import devintel.dto.response.Answer;
import devintel.entity.SourceUnit;
import devintel.exception.Problem;
import devintel.service.SourceService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.io.IOException;
import java.util.List;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/source")
public class SourceController {
  private final SourceService service;

  public SourceController(SourceService service) {
    this.service = service;
  }

  public record ImportRequest(@NotBlank @Size(max = 1000) String path) {}

  @PostMapping("/import")
  public SourceService.ImportResult index(@Valid @RequestBody ImportRequest request) {
    return service.index(request.path());
  }

  @PostMapping(value = "/import/zip", consumes = "multipart/form-data")
  public SourceService.ImportResult upload(@RequestParam("file") MultipartFile file) {
    if (file.isEmpty()) throw new Problem("Select a non-empty ZIP.");
    try (var input = file.getInputStream()) {
      return service.indexZip(input);
    } catch (IOException e) {
      throw new Problem("Cannot read the uploaded ZIP.");
    }
  }

  @PostMapping("/file")
  public List<SourceUnit> file(@Valid @RequestBody ImportRequest request) {
    return service.file(request.path());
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
