package devintel.util;

import com.sun.source.tree.*;
import java.util.function.ToLongFunction;

/**
 * Preserve nesting and early exits for simple Java methods. Never flatten loops or catch blocks.
 */
final class DecisionTrace {
  private final StringBuilder lines = new StringBuilder();
  private final ToLongFunction<Tree> line;
  private boolean conditional;

  private DecisionTrace(ToLongFunction<Tree> line) {
    this.line = line;
  }

  static String describe(MethodTree method, ToLongFunction<Tree> line) {
    var trace = new DecisionTrace(line);
    if (method.getBody() == null
        || !trace.emit(method.getBody(), 0)
        || !trace.conditional
        || trace.lines.length() > 3500) return "";
    return trace.lines.toString();
  }

  private boolean emit(StatementTree statement, int depth) {
    if (depth > 6 || lines.length() > 3500) return false;
    if (statement instanceof BlockTree block) {
      for (var child : block.getStatements()) if (!emit(child, depth)) return false;
      return true;
    }
    if (statement instanceof IfTree branch) {
      conditional = true;
      append(statement, depth, "If " + branch.getCondition());
      if (!emit(branch.getThenStatement(), depth + 1)) return false;
      if (branch.getElseStatement() != null) {
        append(branch.getElseStatement(), depth, "Else");
        return emit(branch.getElseStatement(), depth + 1);
      }
      return true;
    }
    if (statement instanceof ReturnTree exit)
      append(
          statement,
          depth,
          exit.getExpression() == null ? "Return" : "Return " + exit.getExpression());
    else if (statement instanceof ThrowTree exit)
      append(statement, depth, "Throw " + exit.getExpression());
    else if (statement instanceof VariableTree variable && variable.getInitializer() != null)
      append(statement, depth, variable.getName() + " = " + variable.getInitializer());
    else if (statement instanceof ExpressionStatementTree expression)
      append(statement, depth, expression.getExpression().toString());
    else return false;
    return true;
  }

  private void append(Tree node, int depth, String statement) {
    lines
        .append("    ".repeat(depth))
        .append("L")
        .append(line.applyAsLong(node))
        .append("  ")
        .append(statement.replace('\n', ' '))
        .append('\n');
  }
}
