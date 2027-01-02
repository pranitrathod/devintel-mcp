package devintel.service.impl;

import devintel.ai.SourceEmbeddings;
import devintel.dto.response.Answer;
import devintel.dto.response.SourceExcerpt;
import devintel.entity.SourceUnit;
import devintel.exception.Problem;
import devintel.repository.SourceRepository;
import devintel.service.CurrentUser;
import devintel.service.ProjectIndex;
import devintel.service.SourceSearch;
import devintel.util.EvidenceSearch;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class SourceSearchImpl implements SourceSearch {
  private static final Logger log = LoggerFactory.getLogger(SourceSearchImpl.class);
  private final ProjectIndex index;
  private final SourceRepository repository;
  private final SourceEmbeddings model;
  private final EvidenceSearch search;
  private final CurrentUser currentUser;
  private final SourceAnswerService answers;

  public SourceSearchImpl(
      ProjectIndex index,
      SourceRepository repository,
      SourceEmbeddings model,
      EvidenceSearch search,
      CurrentUser currentUser,
      SourceAnswerService answers) {
    this.index = index;
    this.repository = repository;
    this.model = model;
    this.search = search;
    this.currentUser = currentUser;
    this.answers = answers;
  }

  @Override
  public List<SourceExcerpt> file(String path) {
    var result =
        repository.findByOwnerAndPathOrderByFirstLineAscIdAsc(currentUser.username(), path);
    if (result.isEmpty())
      throw new Problem("This file is not in the current index. Refresh the workspace.");
    return SourceExcerpt.fromAll(result);
  }

  @Override
  public List<SourceExcerpt> search(String question) {
    return SourceExcerpt.fromAll(findMatches(question));
  }

  @Override
  public Answer answer(String question) {
    return answers.answer(question, findMatches(question));
  }

  private List<SourceUnit> findMatches(String question) {
    var active = index.snapshot();
    if (active.units().isEmpty()) throw new Problem("Import a project in Source Explorer first.");
    var docs = active.project().documents;
    if (docs.relevant(question) || active.declarations().isEmpty()) return docs.find(question);

    float[] vector = null;
    try {
      vector = active.queryVector(model, question);
    } catch (Problem offline) {
      log.debug("Embeddings unavailable. Searching symbols, text and call links.");
    }
    return search.find(active.units(), question, vector);
  }
}
