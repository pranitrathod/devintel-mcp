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
    String code = null;
    String data = null;
    for (String part : SPLIT.split(text)) {
      String clause = part.strip();
      if (clause.isEmpty()) continue;
      if (requestsRecords(clause)) {
        data = appendRecordRequest(data, clause);
      } else {
        code = code == null ? clause : code + " " + clause;
      }
    }
    if (data == null && code == null) throw new Problem("Enter a question.");
    return new ChatIntent(code, data);
  }

  private static boolean requestsRecords(String clause) {
    if (isOverview(clause)) return false;
    if (clause.matches("(?is)^explain\\s+(select|with)\\b.*")) return true;
    if (!READ.matcher(clause).find() || CODE.matcher(clause).find()) return false;
    // Listing tables describes the imported project and needs no connection to the target.
    return !clause.matches(
        "(?i).*\\b(list|show|give|get) (me )?(all |the )?(database )?tables[?. ]*");
  }

  private static String appendRecordRequest(String previous, String clause) {
    if (previous == null) return clause;
    // A trailing "Show name and orders.id" selects columns of the same result.
    if (clause.matches("(?i)^show [a-z_., ]+$")) return previous + ". " + clause;
    throw new Problem("Ask for one result set at a time or specify a join.");
  }

  private static final String PROJECT =
      "(?:(?:this|the|my|our|an?) )?(?:(?:imported|entire|whole|current|github|java)"
          + " )*(?:project|application|app|repo(?:sitory)?|code ?base)";
  private static final String PURPOSE =
      "(?i)(?:(?:can|could|would) you |please |help me"
          + " )*(?:(?:explain|describe|summari[sz]e|understand|walk me through|tell me about|give"
          + " me (?:a |an )?(?:brief |short |quick )?(?:summary|overview|explanation|description)"
          + " of)(?: (?:to )?me)? %s(?: to me| and (?:its )?architecture| is about)?|what (?:does"
          + " %s do|is %s(?: about| for| used for)?|(?:is )?the purpose of %s|problem does %s"
          + " solve)|how (?:does )?%s works?|how is %s (?:built|structured|designed|organized))";

  static boolean asksAbout(String question, String subject) {
    String q =
        question
            .strip()
            .replaceAll("(?U)\\s+", " ")
            .replaceFirst("(?i)[?.! ]+$", "")
            .replaceFirst(
                "(?i)[, ]+(?:in (?:very )?(?:simple|plain|easy|layman['’]?s?)"
                    + " (?:words|terms|language|english)|simply|briefly|in short|like i(?: am|'m)"
                    + " (?:five|5)|for (?:a )?beginner)$",
                "");
    return q.matches(PURPOSE.replace("%s", subject));
  }

  static boolean isOverview(String question) {
    return asksAbout(question, PROJECT)
        || question.matches("(?is).*\\b(architecture|overview)\\b.*")
        || question.matches("(?i)how does it work[?.! ]*");
  }

  public boolean overview() {
    return code != null && isOverview(code);
  }
}
