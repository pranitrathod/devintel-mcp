package devintel.service;

import devintel.dto.response.Answer;
import devintel.entity.SourceUnit;
import java.util.List;

public interface SourceService {
  int index(String path);

  List<SourceUnit> search(String question);

  Answer answer(String question);
}
