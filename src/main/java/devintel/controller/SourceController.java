package devintel.controller;

import devintel.dto.request.Question;
import devintel.dto.request.SourcePath;
import devintel.dto.response.Answer;
import devintel.dto.response.ImportResult;
import devintel.dto.response.SourceExcerpt;
import devintel.exception.Problem;
import devintel.service.SourceSearch;
import devintel.service.SourceService;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.List;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/source")
public class SourceController {
  private final SourceService imports;
  private final SourceSearch search;

  public SourceController(SourceService imports, SourceSearch search) {
    this.imports = imports;
    this.search = search;
  }

  @PostMapping("/import")
  public ImportResult index(@Valid @RequestBody SourcePath request) {
    return imports.index(request.path());
  }

  @PostMapping(value = "/import/zip", consumes = "multipart/form-data")
  public ImportResult upload(@RequestParam("file") MultipartFile file) {
    if (file.isEmpty()) throw new Problem("Select a non-empty ZIP.");
    try (var input = file.getInputStream()) {
      return imports.indexZip(input);
    } catch (IOException e) {
      throw new Problem("Cannot read the uploaded ZIP.");
    }
  }

  @PostMapping("/file")
  public List<SourceExcerpt> file(@Valid @RequestBody SourcePath request) {
    return search.file(request.path());
  }

  @PostMapping("/search")
  public List<SourceExcerpt> search(@Valid @RequestBody Question q) {
    return search.search(q.question());
  }

  @PostMapping("/ask")
  public Answer ask(@Valid @RequestBody Question q) {
    return search.answer(q.question());
  }
}
