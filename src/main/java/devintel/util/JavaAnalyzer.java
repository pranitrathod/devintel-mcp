package devintel.util;

import com.sun.source.tree.*;
import com.sun.source.util.*;
import devintel.entity.SourceUnit;
import devintel.exception.Problem;
import java.net.URI;
import java.util.*;
import javax.tools.*;
import org.springframework.stereotype.Component;

@Component
public class JavaAnalyzer {
  private static final java.util.regex.Pattern RELATION =
      java.util.regex.Pattern.compile(
          "(?i)\\b(from|join|update|insert\\s+into|delete\\s+from)\\s+([a-z_][\\w.]*)");

  public List<SourceUnit> parse(Map<String, String> files) {
    return parse(files, false);
  }

  public List<SourceUnit> parse(Map<String, String> files, boolean tolerateErrors) {
    var compiler = ToolProvider.getSystemJavaCompiler();
    if (compiler == null) throw new Problem("Use a full Java 21 JDK for indexing.");
    List<SourceUnit> result = new ArrayList<>();
    var diagnostics = new DiagnosticCollector<JavaFileObject>();
    Map<URI, String> names = new HashMap<>();
    List<JavaFileObject> inputs = new ArrayList<>();
    files.forEach(
        (name, text) -> {
          URI uri = URI.create("string:///Source" + inputs.size() + ".java");
          names.put(uri, name);
          inputs.add(
              new SimpleJavaFileObject(uri, JavaFileObject.Kind.SOURCE) {
                public CharSequence getCharContent(boolean ignored) {
                  return text;
                }
              });
        });
    try (var manager = compiler.getStandardFileManager(diagnostics, null, null)) {
      var task =
          (JavacTask)
              compiler.getTask(null, manager, diagnostics, List.of("-proc:none"), null, inputs);
      for (var unit : task.parse()) {
        String name = names.get(unit.getSourceFile().toUri());
        var positions = Trees.instance(task).getSourcePositions();
        for (var declaration : unit.getTypeDecls())
          if (declaration instanceof ClassTree type)
            index(type, unit, positions, name, files.get(name), result);
      }
    } catch (java.io.IOException e) {
      throw new Problem("Java parsing failed.");
    }
    for (var d : diagnostics.getDiagnostics())
      if (d.getKind() == Diagnostic.Kind.ERROR) {
        var path = d.getSource() == null ? null : names.get(d.getSource().toUri());
        if (!tolerateErrors || path == null)
          throw new Problem("Syntax error at " + path + ":" + d.getLineNumber());
        result.removeIf(u -> path.equals(u.path));
      }
    if (!tolerateErrors && (result.isEmpty() || result.size() > 6000))
      throw new Problem("Select a Java project with 1–6000 declarations.");
    return result;
  }

  private void index(
      ClassTree type,
      CompilationUnitTree unit,
      SourcePositions pos,
      String path,
      String source,
      List<SourceUnit> result) {
    String owner = type.getSimpleName().toString();
    Map<String, String> variables = new HashMap<>();
    Set<String> dependencies = new LinkedHashSet<>();
    StringBuilder fields = new StringBuilder();
    for (var member : type.getMembers())
      if (member instanceof VariableTree field && field.getType() != null) {
        variables.put(field.getName().toString(), simple(field.getType()));
        fields.append(field).append("\n");
      }
    dependencies.addAll(variables.values());
    type.getImplementsClause().forEach(t -> dependencies.add(simple(t)));
    if (type.getExtendsClause() != null) dependencies.add(simple(type.getExtendsClause()));
    for (var parent : type.getImplementsClause())
      if (parent instanceof ParameterizedTypeTree p && !p.getTypeArguments().isEmpty())
        dependencies.add(simple(p.getTypeArguments().getFirst()));
    String summary =
        type.getModifiers().getAnnotations()
            + " "
            + type.getKind()
            + " "
            + owner
            + " "
            + type.getImplementsClause()
            + " "
            + fields;
    int start = (int) pos.getStartPosition(unit, type);
    int end = (int) pos.getEndPosition(unit, type);
    if (start < 0 || end <= start) return;
    int firstMethod = end;
    for (var member : type.getMembers())
      if (member instanceof MethodTree method) {
        int a = (int) pos.getStartPosition(unit, method),
            b = (int) pos.getEndPosition(unit, method);
        if (a < 0 || a >= b) continue;
        firstMethod = Math.min(firstMethod, a);
        var calls = new LinkedHashSet<String>();
        var contracts = new LinkedHashSet<String>();
        type.getImplementsClause().forEach(t -> contracts.add(simple(t) + "." + method.getName()));
        var scope = new HashMap<>(variables);
        Set<String> observations = new LinkedHashSet<>();
        new TreeScanner<Void, Void>() {
          private String line(Tree node) {
            return " L" + unit.getLineMap().getLineNumber(pos.getStartPosition(unit, node));
          }

          @Override
          public Void visitLiteral(LiteralTree node, Void unused) {
            if (node.getValue() instanceof String text
                && text.matches("(?is)\\s*(select|with|insert|update|delete|from|join)\\b.*")) {
              var relation = RELATION.matcher(text.stripLeading());
              while (relation.find())
                if (!relation.group(1).equalsIgnoreCase("update") || relation.start() == 0)
                  observations.add("SQL/JPQL candidate " + relation.group() + line(node));
            }
            return super.visitLiteral(node, unused);
          }

          @Override
          public Void visitCatch(CatchTree node, Void unused) {
            observations.add("catches " + node.getParameter().getType() + line(node));
            return super.visitCatch(node, unused);
          }

          @Override
          public Void visitThrow(ThrowTree node, Void unused) {
            observations.add("throw" + line(node));
            return super.visitThrow(node, unused);
          }

          @Override
          public Void visitVariable(VariableTree v, Void unused) {
            if (v.getType() != null) scope.put(v.getName().toString(), simple(v.getType()));
            return super.visitVariable(v, unused);
          }

          @Override
          public Void visitMethodInvocation(MethodInvocationTree call, Void unused) {
            var select = call.getMethodSelect();
            if (select instanceof MemberSelectTree m) {
              String receiver = m.getExpression().toString().replaceFirst("^this\\.", "");
              String target =
                  receiver.equals("this") ? owner : scope.getOrDefault(receiver, receiver);
              if (target.matches("[A-Z_$][\\w$]*")) calls.add(target + "." + m.getIdentifier());
            } else calls.add(owner + "." + select);
            return super.visitMethodInvocation(call, unused);
          }
        }.scan(method, null);
        String facts =
            type.getModifiers().getAnnotations()
                + " "
                + method.getModifiers().getAnnotations()
                + " calls "
                + calls;
        if (method.getReturnType() != null) {
          facts +=
              " returns "
                  + method.getReturnType()
                  + " parameters "
                  + method.getParameters().stream().map(v -> v.getName().toString()).toList();
        }
        if (!observations.isEmpty()) facts += " " + observations;
        if (!contracts.isEmpty()) facts += " possible contracts " + contracts;
        String trace =
            DecisionTrace.describe(
                method, node -> unit.getLineMap().getLineNumber(pos.getStartPosition(unit, node)));
        if (!trace.isBlank()) facts += "\nDecision trace\n" + trace;
        calls.addAll(contracts);
        result.add(chunk(unit, path, owner + "." + method.getName(), source, a, b, facts, calls));
      }
    result.add(chunk(unit, path, owner, source, start, firstMethod, summary, dependencies));
    for (var member : type.getMembers())
      if (member instanceof ClassTree nested) index(nested, unit, pos, path, source, result);
  }

  private String simple(Tree t) {
    return t.toString().split("<")[0].replaceFirst(".*\\.", "");
  }

  private SourceUnit chunk(
      CompilationUnitTree unit,
      String path,
      String symbol,
      String source,
      int start,
      int end,
      String facts,
      Set<String> links) {
    var lines = unit.getLineMap();
    return new SourceUnit(
        symbol,
        path,
        (int) lines.getLineNumber(start),
        (int) lines.getLineNumber(end - 1),
        source.substring(start, end),
        facts,
        String.join(" ", links));
  }
}
