package devintel.util;

import devintel.exception.Problem;
import java.util.regex.Pattern;

/** Route only explicit record requests to the reader. Never send model-generated prose to SQL. */
public record ChatIntent(String code, String data) {
  private static final Pattern READ =
      Pattern.compile(
          "(?i)^(?:(?:can|could|would) you |please |now |also |then |i want (?:to"
              + " )?)*(?:get|give|show|fetch|retrieve|display|return|list|find|read|select|count|join|pull|query|bring|look"
              + " up|how many|what are the (?:rows|records)|data (?:from|of)|rows (?:of|from))\\b");
  private static final Pattern CODE =
      Pattern.compile(
          "(?i)\\b(explain|how (?!many)|why|where is|which"
              + " (?:api|method|class|service)|source|code|logic|architecture|overview|apis?|controller|repositories|methods?|classes|endpoints?|mappings?|used|validations?|workflow|implements|calls?|flow|schema)\\b");
  private static final Pattern SPLIT =
      Pattern.compile(
          "(?i)(?:\\s+(?:and|then|also)\\s+|[,?.]\\s+)(?=(?:(?:then|also|please|now)"
              + " )*(?:explain|how|which|where|what|why|show|give|get|list|fetch|return|display|find|count|retrieve|pull)\\b)");

  public static ChatIntent parse(String text) {
    String code = null, data = null;
    for (String part : SPLIT.split(text)) {
      String clause = part.strip();
      if (clause.isEmpty()) continue;
      if (clause.matches("(?is)^explain\\s+(select|with)\\b.*")
          || READ.matcher(clause).find()
              && !CODE.matcher(clause).find()
              && !clause.matches(
                  "(?i).*\\b(list|show|give|get) (me )?(all |the )?(database )?tables[?. ]*")) {
        if (data != null) {
          if (clause.matches("(?i)^show [a-z_., ]+$")) data += ". " + clause;
          else throw new Problem("Ask for one result set at a time or specify a join.");
        } else data = clause;
      } else code = code == null ? clause : code + " " + clause;
    }
    if (data == null && code == null) throw new Problem("Enter a question.");
    return new ChatIntent(code, data);
  }

  public boolean overview() {
    return code != null
        && code.matches(
            "(?is).*(architecture|overview|what does this (app|project|repo).*|how (does"
                + " )?(this|the|it) (project |application |app |repo )?works?|explain (this|the)"
                + " (project|application|repo)|how is (this|the) project.*).*");
  }
}
