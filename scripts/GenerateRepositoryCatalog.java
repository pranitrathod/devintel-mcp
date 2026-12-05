import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.JavacTask;
import com.sun.source.util.Trees;
import javax.tools.ToolProvider;
import java.nio.file.*;
import java.util.*;

/** Build-time index of declared Java types; no source bodies are published. */
class GenerateRepositoryCatalog {
    public static void main(String[] args) throws Exception {
        Path root = Path.of(args[0]).toAbsolutePath().normalize();
        Path output = Path.of(args[1]);
        List<Path> files;
        try (var stream = Files.walk(root)) {
            files = stream.filter(Files::isRegularFile)
                    .filter(p -> root.relativize(p).toString().replace('\\', '/').contains("/src/main/java/"))
                    .filter(p -> p.toString().endsWith(".java")).sorted().toList();
        }
        if (files.isEmpty()) throw new IllegalStateException("No Java source files found");
        var compiler = ToolProvider.getSystemJavaCompiler();
        List<String> rows = new ArrayList<>();
        var diagnostics = new javax.tools.DiagnosticCollector<javax.tools.JavaFileObject>();
        try (var manager = compiler.getStandardFileManager(diagnostics, null, java.nio.charset.StandardCharsets.UTF_8)) {
            var task = (JavacTask) compiler.getTask(null, manager, diagnostics, List.of("-proc:none"), null, manager.getJavaFileObjectsFromPaths(files));
            var trees = Trees.instance(task);
            for (CompilationUnitTree unit : task.parse()) {
                String path = root.relativize(Path.of(unit.getSourceFile().toUri())).toString().replace('\\', '/');
                String prefix = unit.getPackageName() == null ? "" : unit.getPackageName() + ".";
                for (Tree declaration : unit.getTypeDecls()) {
                    if (declaration instanceof ClassTree type) collect(unit, type, prefix, path, trees, rows);
                }
            }
        }
        if (diagnostics.getDiagnostics().stream().anyMatch(d -> d.getKind() == javax.tools.Diagnostic.Kind.ERROR)) {
            throw new IllegalStateException("Java source parsing failed: " + diagnostics.getDiagnostics());
        }
        if (rows.isEmpty()) throw new IllegalStateException("No Java declarations found");
        Files.createDirectories(output.toAbsolutePath().getParent());
        Files.write(output, rows.stream().sorted().toList(), java.nio.charset.StandardCharsets.UTF_8);
    }

    private static void collect(CompilationUnitTree unit, ClassTree type, String prefix, String path, Trees trees, List<String> rows) {
        String name = prefix + type.getSimpleName();
        long start = trees.getSourcePositions().getStartPosition(unit, type);
        long line = unit.getLineMap().getLineNumber(start);
        rows.add(name + "\t" + type.getKind() + "\t" + path + "\t" + line);
        for (Tree member : type.getMembers()) {
            if (member instanceof ClassTree nested) collect(unit, nested, name + ".", path, trees, rows);
        }
    }
}
