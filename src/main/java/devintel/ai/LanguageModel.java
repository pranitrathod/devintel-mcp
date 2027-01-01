package devintel.ai;

import java.util.List;

public interface LanguageModel {
  String ask(String instructions, String input);

  Explanation explain(String instructions, String input, int excerptCount);

  record Explanation(String answer, List<Integer> sources) {}
}
