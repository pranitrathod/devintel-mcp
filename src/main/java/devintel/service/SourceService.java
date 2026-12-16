package devintel.service;

import devintel.dto.response.Answer;
import devintel.entity.SourceUnit;
import java.util.List;

public interface SourceService {
  record ImportResult(
      int declarations,
      int files,
      int textFiles,
      int javaFallbacks,
      int skipped,
      boolean embeddingFailed) {}

  ImportResult index(String path);

  ImportResult indexZip(java.io.InputStream input);

  List<SourceUnit> file(String path);

  List<SourceUnit> search(String question);

  Answer answer(String question);
}
