package devintel.service.impl;

import devintel.dto.response.ImportResult;
import devintel.service.CurrentUser;
import devintel.service.SourceService;
import devintel.util.ProjectReader;
import java.io.InputStream;
import org.springframework.stereotype.Service;

@Service
public class SourceServiceImpl implements SourceService {
  private final CurrentUser currentUser;
  private final ProjectReader projects;
  private final SourceParser parser;
  private final DeclarationEmbeddings embeddings;
  private final SourceIndexWriter writer;

  public SourceServiceImpl(
      CurrentUser currentUser,
      ProjectReader projects,
      SourceParser parser,
      DeclarationEmbeddings embeddings,
      SourceIndexWriter writer) {
    this.currentUser = currentUser;
    this.projects = projects;
    this.parser = parser;
    this.embeddings = embeddings;
    this.writer = writer;
  }

  @Override
  public ImportResult index(String path) {
    return importSources(projects.read(path));
  }

  @Override
  public ImportResult indexZip(InputStream input) {
    return importSources(projects.archive(input));
  }

  private ImportResult importSources(ProjectReader.Sources sources) {
    String owner = currentUser.username();
    var parsed = parser.parse(sources.files());
    boolean embeddingFailed = !embeddings.embedDeclarations(parsed.units());
    writer.replace(owner, parsed.units());
    return new ImportResult(
        parsed.units().size(),
        sources.files().size(),
        parsed.textFiles(),
        parsed.javaFallbacks(),
        sources.skipped(),
        embeddingFailed);
  }
}
