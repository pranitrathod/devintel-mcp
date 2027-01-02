package devintel.service.impl;

import devintel.ai.SourceEmbeddings;
import devintel.entity.SourceUnit;
import devintel.exception.Problem;
import java.util.Arrays;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
final class DeclarationEmbeddings {
  private static final int BATCH_SIZE = 32;
  private final SourceEmbeddings model;

  DeclarationEmbeddings(SourceEmbeddings model) {
    this.model = model;
  }

  // TextSources ranks non-Java excerpts directly. Only Java declarations need vectors.
  boolean embedDeclarations(List<SourceUnit> units) {
    var declarations = units.stream().filter(unit -> !unit.textSource()).toList();
    try {
      for (int start = 0; start < declarations.size(); start += BATCH_SIZE) {
        var batch = declarations.subList(start, Math.min(start + BATCH_SIZE, declarations.size()));
        var inputs = batch.stream().map(unit -> unit.symbol + " " + unit.body).toList();
        var vectors = model.embedBatch(inputs);
        if (vectors.isEmpty()) return true; // Embeddings disabled.
        for (int i = 0; i < batch.size(); i++)
          batch.get(i).embedding = Arrays.toString(vectors.get(i));
      }
      return true;
    } catch (Problem offline) {
      // Partial vectors would favor whichever files happened to be imported first.
      declarations.forEach(unit -> unit.embedding = null);
      return false;
    }
  }
}
