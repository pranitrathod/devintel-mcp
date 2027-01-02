package devintel.dto.response;

import devintel.entity.SourceUnit;
import java.util.Collection;
import java.util.List;

/** Keep the API stable as the index schema changes. Owner and embedding are internal. */
public record SourceExcerpt(
    Long id,
    String symbol,
    String path,
    int firstLine,
    int lastLine,
    String body,
    String facts,
    String links) {
  public static SourceExcerpt from(SourceUnit unit) {
    return new SourceExcerpt(
        unit.id,
        unit.symbol,
        unit.path,
        unit.firstLine,
        unit.lastLine,
        unit.body,
        unit.facts,
        unit.links);
  }

  public static List<SourceExcerpt> fromAll(Collection<SourceUnit> units) {
    return units.stream().map(SourceExcerpt::from).toList();
  }
}
