package devintel.service.impl;

import devintel.entity.SourceUnit;
import devintel.exception.Problem;
import devintel.repository.AccountRepository;
import devintel.repository.SourceRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SourceIndexWriter {
  private final AccountRepository accounts;
  private final SourceRepository sources;

  public SourceIndexWriter(AccountRepository accounts, SourceRepository sources) {
    this.accounts = accounts;
    this.sources = sources;
  }

  // The account exists even on the first import. Lock it across application instances.
  // Network calls, parsing and embedding all finish before we open this transaction.
  @Transactional(timeout = 60)
  public void replace(String owner, List<SourceUnit> units) {
    if (units.isEmpty()) throw new Problem("No source files to import.");
    if (units.stream().anyMatch(unit -> unit.id != null)) {
      throw new Problem("Only newly parsed source files can replace an index.");
    }
    accounts.findForUpdate(owner).orElseThrow(() -> new Problem("Account no longer exists."));
    units.forEach(unit -> unit.assignTo(owner));
    sources.deleteIndex(owner);
    sources.saveAll(units);
  }
}
