package io.devintel.aigateway;

import com.github.javaparser.*;
import com.github.javaparser.ast.body.*;
import com.github.javaparser.ast.expr.AnnotationExpr;
import com.github.javaparser.ast.type.ClassOrInterfaceType;
import org.springframework.stereotype.Service;
import java.util.*;
import java.util.stream.Collectors;

@Service
class CodeGraph {
    record Source(String path,String text) {}
    record Route(String mapping,String method,int line,List<String> calls) {}
    record Unit(String name,String path,List<String> dependencies,List<Route> routes,List<String> methods) {}
    record Graph(String repository,List<Unit> units,List<String> skipped,List<JavaEvidence.Method> evidence) {}

    Graph analyze(String repository,List<Source> files) {
        var parser = new JavaParser(new ParserConfiguration().setLanguageLevel(ParserConfiguration.LanguageLevel.JAVA_21));
        var index = new JavaEvidence();
        var raw = new ArrayList<Unit>();
        var skipped = new ArrayList<String>();
        for (Source source : files) {
            var parsed = parser.parse(source.text());
            if (!parsed.isSuccessful()) { skipped.add(source.path()); continue; }
            for (var type : parsed.getResult().orElseThrow().getTypes()) {
                index.index(type,source.path());
                var name = type.getNameAsString();
                var refs = type.findAll(ClassOrInterfaceType.class).stream().map(ClassOrInterfaceType::getNameAsString)
                    .filter(n -> !name.equals(n)).distinct().sorted().toList();
                String prefix = type.getAnnotationByName("RequestMapping").map(this::path).orElse("");
                var routes = new ArrayList<Route>();
                for (var method : type.getMethods()) {
                    for (var annotation : method.getAnnotations()) {
                        var key = annotation.getNameAsString();
                        if (!key.endsWith("Mapping")) continue;
                        var verb = key.replace("Mapping","").toUpperCase(Locale.ROOT);
                        var calls = method.findAll(com.github.javaparser.ast.expr.MethodCallExpr.class).stream()
                            .filter(c -> c.getScope().isPresent() && c.getScope().get().isNameExpr())
                            .map(c -> c.getScope().get()+"."+c.getNameAsString()+"()").distinct().limit(24).toList();
                        routes.add(new Route((verb.equals("REQUEST")?"ANY":verb)+" "+("/"+prefix+"/"+path(annotation)).replaceAll("/+","/").replaceAll("(?<=.)/$",""),
                            method.getNameAsString(),method.getBegin().orElseThrow().line,calls));
                    }
                }
                raw.add(new Unit(name,source.path(),refs,routes,type.getMethods().stream().map(MethodDeclaration::getNameAsString).distinct().toList()));
            }
        }
        var counts = raw.stream().collect(Collectors.groupingBy(Unit::name,Collectors.counting()));
        var evidence = index.resolve();
        // A controller injected through an interface also depends on its sole local implementation.
        Map<String, Set<String>> dispatched = new HashMap<>();
        for (var method : evidence) {
            for (String call : method.invokes()) {
                String target = call.substring(0, call.lastIndexOf('.'));
                if (!target.equals(method.owner()))
                    dispatched.computeIfAbsent(method.owner(), ignored -> new TreeSet<>()).add(target);
            }
        }
        var units = raw.stream().map(u -> {
            var dependencies = new TreeSet<>(u.dependencies());
            dependencies.addAll(dispatched.getOrDefault(u.name(), Set.of()));
            dependencies.removeIf(name -> counts.getOrDefault(name, 0L) != 1);
            return new Unit(u.name(), u.path(), List.copyOf(dependencies), u.routes(), u.methods());
        }).toList();
        return new Graph(repository, units, skipped, evidence);
    }

    private String path(AnnotationExpr annotation) {
        if (annotation.isSingleMemberAnnotationExpr()) {
            var value = annotation.asSingleMemberAnnotationExpr().getMemberValue();
            if(value.isStringLiteralExpr()) return value.asStringLiteralExpr().asString();
            return "?";
        }
        if(annotation.isNormalAnnotationExpr()) return annotation.asNormalAnnotationExpr().getPairs().stream()
            .filter(p -> Set.of("path","value").contains(p.getNameAsString())).findFirst()
            .map(p -> p.getValue().isStringLiteralExpr()?p.getValue().asStringLiteralExpr().asString():"?").orElse("");
        return "";
    }
}
