package devintel.service;

import devintel.ai.LocalModel;
import devintel.entity.SourceUnit;
import devintel.repository.SourceRepository;
import devintel.util.ProjectContext;
import java.util.List;
import org.springframework.stereotype.Component;

/** Keep one snapshot in memory and reuse it only for the same owner and revision. */
@Component
public class ProjectIndex {
  private final SourceRepository repository;
  private final CurrentUser currentUser;
  private String cachedOwner;
  private Snapshot cached;

  public ProjectIndex(SourceRepository repository, CurrentUser currentUser) {
    this.currentUser = currentUser;
    this.repository = repository;
  }

  public synchronized Snapshot snapshot() {
    String owner = currentUser.username();
    if (!owner.equals(cachedOwner) || cached.project().revision != repository.revision(owner)) {
      var units = List.copyOf(repository.findByOwnerOrderById(owner));
      var declarations = units.stream().filter(unit -> !unit.textSource()).toList();
      boolean hasVectors = declarations.stream().anyMatch(unit -> unit.embedding != null);
      cached = new Snapshot(units, new ProjectContext(units), declarations, hasVectors);
      cachedOwner = owner;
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
