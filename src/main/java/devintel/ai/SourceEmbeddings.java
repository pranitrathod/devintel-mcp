package devintel.ai;

import java.util.List;

public interface SourceEmbeddings {
  float[] embed(String text);

  List<float[]> embedBatch(List<String> texts);
}
