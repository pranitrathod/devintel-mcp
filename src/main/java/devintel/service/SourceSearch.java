package devintel.service;

import devintel.dto.response.Answer;
import devintel.dto.response.SourceExcerpt;
import java.util.List;

public interface SourceSearch {
  List<SourceExcerpt> file(String path);

  List<SourceExcerpt> search(String question);

  Answer answer(String question);
}
