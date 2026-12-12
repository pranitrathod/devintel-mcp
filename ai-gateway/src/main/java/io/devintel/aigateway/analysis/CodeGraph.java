package io.devintel.aigateway.analysis;

import com.github.javaparser.JavaParser;
import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;
import com.github.javaparser.ast.expr.AnnotationExpr;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.type.ClassOrInterfaceType;
import io.devintel.aigateway.dto.CodeGraphDtos.*;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/** Builds a static source graph; it does not execute or compile imported repositories. */
@Service
public class CodeGraph {
    public Graph analyze(String repository, List<Source> files) {
        JavaParser parser = new JavaParser(new ParserConfiguration()
            .setLanguageLevel(ParserConfiguration.LanguageLevel.JAVA_21));
        JavaEvidence index = new JavaEvidence();
        List<Unit> units = new ArrayList<>();
        List<String> skipped = new ArrayList<>();

        for (Source source : files) {
            var parsed = parser.parse(source.text());
            if (!parsed.isSuccessful()) {
                skipped.add(source.path());
                continue;
            }
            for (TypeDeclaration<?> type : parsed.getResult().orElseThrow().getTypes()) {
                index.index(type, source.path());
                units.add(describeType(type, source.path()));
            }
        }

        List<Method> evidence = index.resolve();
        return new Graph(repository, resolveDependencies(units, evidence), skipped, evidence);
    }

    private Unit describeType(TypeDeclaration<?> type, String sourcePath) {
        String name = type.getNameAsString();
        List<String> references = type.findAll(ClassOrInterfaceType.class).stream()
            .map(ClassOrInterfaceType::getNameAsString)
            .filter(reference -> !name.equals(reference))
            .distinct().sorted().toList();
        List<String> methods = type.getMethods().stream()
            .map(MethodDeclaration::getNameAsString).distinct().toList();
        return new Unit(name, sourcePath, references, findRoutes(type), methods);
    }

    private List<Route> findRoutes(TypeDeclaration<?> type) {
        String prefix = type.getAnnotationByName("RequestMapping").map(this::mappingPath).orElse("");
        List<Route> routes = new ArrayList<>();
        for (MethodDeclaration method : type.getMethods()) {
            for (AnnotationExpr annotation : method.getAnnotations()) {
                String name = annotation.getNameAsString();
                if (!name.endsWith("Mapping")) {
                    continue;
                }
                String verb = name.replace("Mapping", "").toUpperCase(Locale.ROOT);
                String path = ("/" + prefix + "/" + mappingPath(annotation))
                    .replaceAll("/+", "/").replaceAll("(?<=.)/$", "");
                routes.add(new Route((verb.equals("REQUEST") ? "ANY" : verb) + " " + path,
                    method.getNameAsString(), method.getBegin().orElseThrow().line, scopedCalls(method)));
            }
        }
        return routes;
    }

    private List<String> scopedCalls(MethodDeclaration method) {
        return method.findAll(MethodCallExpr.class).stream()
            .filter(call -> call.getScope().isPresent() && call.getScope().get().isNameExpr())
            .map(call -> call.getScope().get() + "." + call.getNameAsString() + "()")
            .distinct().limit(24).toList();
    }

    private List<Unit> resolveDependencies(List<Unit> units, List<Method> evidence) {
        Map<String, Long> counts = units.stream().collect(Collectors.groupingBy(Unit::name, Collectors.counting()));
        Map<String, Set<String>> dispatched = new HashMap<>();
        // An interface injection can resolve to its sole local implementation.
        for (Method method : evidence) {
            for (String call : method.invokes()) {
                String target = call.substring(0, call.lastIndexOf('.'));
                if (!target.equals(method.owner())) {
                    dispatched.computeIfAbsent(method.owner(), ignored -> new TreeSet<>()).add(target);
                }
            }
        }
        return units.stream().map(unit -> {
            Set<String> dependencies = new TreeSet<>(unit.dependencies());
            dependencies.addAll(dispatched.getOrDefault(unit.name(), Set.of()));
            // Exclude unknown types and ambiguous simple names.
            dependencies.removeIf(name -> counts.getOrDefault(name, 0L) != 1);
            return new Unit(unit.name(), unit.path(), List.copyOf(dependencies), unit.routes(), unit.methods());
        }).toList();
    }

    private String mappingPath(AnnotationExpr annotation) {
        if (annotation.isSingleMemberAnnotationExpr()) {
            var value = annotation.asSingleMemberAnnotationExpr().getMemberValue();
            return value.isStringLiteralExpr() ? value.asStringLiteralExpr().asString() : "?";
        }
        if (annotation.isNormalAnnotationExpr()) {
            return annotation.asNormalAnnotationExpr().getPairs().stream()
                .filter(pair -> Set.of("path", "value").contains(pair.getNameAsString()))
                .findFirst()
                .map(pair -> pair.getValue().isStringLiteralExpr()
                    ? pair.getValue().asStringLiteralExpr().asString() : "?")
                .orElse("");
        }
        return "";
    }
}
