package devintel.service;

import devintel.ai.LocalModel;
import devintel.entity.SourceUnit;
import devintel.repository.SourceRepository;
import devintel.util.ProjectContext;
import java.util.List;
import org.springframework.stereotype.Component;

/** Chat and the explorer share one snapshot. Imports replace all rows with fresh sequence IDs. */
@Component
public class ProjectIndex {
  private final SourceRepository repository;
  private Snapshot cached;

  public ProjectIndex(SourceRepository repository) {
    this.repository = repository;
  }

  public synchronized Snapshot snapshot() {
    if (cached == null || cached.project().revision != repository.revision()) {
      var units = List.copyOf(repository.findAll());
      var declarations = units.stream().filter(unit -> !unit.textSource()).toList();
      boolean hasVectors = declarations.stream().anyMatch(unit -> unit.embedding != null);
      cached = new Snapshot(units, new ProjectContext(units), declarations, hasVectors);
    }
    return cached;
  }

  public record Snapshot(
      List<SourceUnit> units,
      ProjectContext project,
      List<SourceUnit> declarations,
      boolean hasVectors) {
    public float[] queryVector(LocalModel model, String question) {
      return hasVectors ? model.embed(question) : null;
    }
  }
}
