package devintel.service;

import devintel.ai.SourceEmbeddings;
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

  private record CachedIndex(String owner, Snapshot snapshot) {}

  private volatile CachedIndex cached;

  public ProjectIndex(SourceRepository repository, CurrentUser currentUser) {
    this.currentUser = currentUser;
    this.repository = repository;
  }

  public Snapshot snapshot() {
    String owner = currentUser.username();
    var current = cached;
    if (current != null
        && owner.equals(current.owner())
        && current.snapshot().project().revision == repository.revision(owner)) {
      return current.snapshot();
    }

    var units = List.copyOf(repository.findByOwnerOrderById(owner));
    var declarations = units.stream().filter(unit -> !unit.textSource()).toList();
    boolean hasVectors = declarations.stream().anyMatch(unit -> unit.embedding != null);
    var snapshot = new Snapshot(units, new ProjectContext(units), declarations, hasVectors);
    // Publish the owner and data together. A concurrent reader must get its own local snapshot.
    cached = new CachedIndex(owner, snapshot);
    return snapshot;
  }

  public record Snapshot(
      List<SourceUnit> units,
      ProjectContext project,
      List<SourceUnit> declarations,
      boolean hasVectors) {
    public float[] queryVector(SourceEmbeddings model, String question) {
      return hasVectors ? model.embed(question) : null;
    }
  }
}
