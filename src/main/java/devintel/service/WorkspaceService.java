package devintel.service;

import devintel.config.Target;
import devintel.dto.response.Workspace;
import devintel.entity.SourceUnit;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class WorkspaceService {
  private final ProjectIndex index;
  private final CurrentUser currentUser;
  private final Target target;

  public WorkspaceService(ProjectIndex index, CurrentUser currentUser, Target target) {
    this.index = index;
    this.currentUser = currentUser;
    this.target = target;
  }

  public Workspace current() {
    var snapshot = index.snapshot();
    var project = snapshot.project();
    var endpoints =
        project.endpoints().stream()
            .map(Workspace.Endpoint::from)
            .sorted(Comparator.comparing(Workspace.Endpoint::symbol))
            .toList();
    return new Workspace(
        snapshot.units().size(),
        target.qualifiedName(),
        project.tables(),
        project.revision,
        target.tables.contains("rm_asset_master"),
        currentUser.username(),
        applicationName(snapshot.units()),
        project.documents.paths(),
        endpoints);
  }

  private String applicationName(List<SourceUnit> units) {
    return units.stream()
        .filter(
            u ->
                !u.path.contains("src/test/")
                    && !u.symbol.contains(".")
                    && u.body.contains("@SpringBootApplication"))
        .map(u -> u.symbol.replaceFirst("(Application|App)$", ""))
        .filter(name -> !name.isBlank())
        .sorted()
        .findFirst()
        .orElse("");
  }
}
