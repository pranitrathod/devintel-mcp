package io.devintel.aigateway.analysis;

import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;
import com.github.javaparser.ast.expr.AnnotationExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.MethodCallExpr;
import io.devintel.aigateway.dto.CodeGraphDtos.Access;
import io.devintel.aigateway.dto.CodeGraphDtos.Method;
import java.util.*;
import java.util.regex.Pattern;

/** Collects static call and persistence evidence without executing imported code or returning SQL literals. */
final class JavaEvidence {
    private static final Pattern SQL = Pattern.compile(
        "(?i)\\b(delete\\s+from|insert\\s+into|merge\\s+into|update|from|join|call|exec)\\s+([a-z_][a-z0-9_.$]*)");
    private static final Set<String> SQL_METHODS = Set.of(
        "query", "update", "queryForList", "queryForMap", "queryForObject",
        "execute", "batchUpdate", "prepareStatement", "prepareCall", "createNativeQuery", "createQuery");

    private final Map<String, Set<String>> implementations = new HashMap<>();
    private final Map<String, String> tables = new HashMap<>();
    private final Map<String, String> repositories = new HashMap<>();
    private final Set<String> duplicateNames = new HashSet<>();
    private final Set<String> names = new HashSet<>();
    private final List<Method> facts = new ArrayList<>();

    void index(TypeDeclaration<?> type, String path) {
        String owner = type.getNameAsString();
        if (!names.add(owner)) {
            duplicateNames.add(owner);
        }
        indexTable(type, owner, path);
        indexContracts(type, owner);

        Map<String, String> fields = new HashMap<>();
        for (var field : type.getFields()) {
            for (var variable : field.getVariables()) {
                fields.put(variable.getNameAsString(), variable.getType().asString());
            }
        }

        for (MethodDeclaration method : type.getMethods()) {
            Set<String> calls = new LinkedHashSet<>();
            Set<String> invokes = new LinkedHashSet<>();
            Set<Access> data = new LinkedHashSet<>();

            collectAnnotatedQueries(method, data);
            for (MethodCallExpr call : method.findAll(MethodCallExpr.class)) {
                collectCall(call, owner, fields, calls, invokes);
                if (SQL_METHODS.contains(call.getNameAsString()) && !call.getArguments().isEmpty()) {
                    collectSql(literal(call.getArgument(0)), line(call),
                        call.getNameAsString().equals("createQuery"), data);
                }
            }

            facts.add(new Method(owner, method.getNameAsString(), path, line(method),
                calls.stream().limit(36).toList(), List.copyOf(invokes), List.copyOf(data)));
        }
    }

    private void indexTable(TypeDeclaration<?> type, String owner, String path) {
        type.getAnnotationByName("Table").ifPresent(annotation -> {
            String table = attribute(annotation, "name");
            String schema = attribute(annotation, "schema");
            if (!table.isBlank()) {
                String qualified = schema.isBlank() ? table : schema + "." + table;
                tables.put(owner, qualified);
                facts.add(new Method(owner, "@Table", path, line(annotation), List.of(), List.of(),
                    List.of(new Access("ENTITY", qualified, line(annotation)))));
            }
        });
    }

    private void indexContracts(TypeDeclaration<?> type, String owner) {
        if (!(type instanceof ClassOrInterfaceDeclaration declaration)) {
            return;
        }
        for (var contract : declaration.getImplementedTypes()) {
            implementations.computeIfAbsent(contract.getNameAsString(), ignored -> new HashSet<>()).add(owner);
        }
        for (var base : declaration.getExtendedTypes()) {
            if (base.getNameAsString().endsWith("Repository")) {
                base.getTypeArguments().filter(arguments -> !arguments.isEmpty())
                    .ifPresent(arguments -> repositories.put(owner, arguments.get(0).asString()));
            }
        }
    }

    private void collectAnnotatedQueries(MethodDeclaration method, Set<Access> data) {
        for (AnnotationExpr annotation : method.getAnnotations()) {
            if (annotation.getNameAsString().equals("Query")) {
                boolean jpql = !annotation.toString().matches("(?s).*nativeQuery\\s*=\\s*true.*");
                collectSql(attribute(annotation, "value"), line(annotation), jpql, data);
            }
            if (annotation.getNameAsString().equals("Procedure")) {
                String procedure = attribute(annotation, "procedureName");
                if (procedure.isBlank()) {
                    procedure = attribute(annotation, "value");
                }
                if (!procedure.isBlank()) {
                    data.add(new Access("CALL", procedure, line(annotation)));
                }
            }
        }
    }

    private void collectCall(MethodCallExpr call, String owner, Map<String, String> fields,
                             Set<String> calls, Set<String> invokes) {
        String scope = call.getScope()
            .filter(expression -> expression.isNameExpr() || expression.isThisExpr() || expression.isFieldAccessExpr())
            .map(Object::toString).orElse(call.getScope().isEmpty() ? "this" : "");
        if (scope.startsWith("this.")) {
            scope = scope.substring(5);
        }
        if (scope.isEmpty() || !scope.matches("[a-zA-Z0-9_$.]+")) {
            return;
        }
        String target = scope.equals("this") ? owner : fields.getOrDefault(scope, scope);
        String qualifiedCall = target + "." + call.getNameAsString();
        calls.add(qualifiedCall);
        if (fields.containsKey(scope) || scope.equals("this") || Character.isUpperCase(scope.charAt(0))) {
            invokes.add(qualifiedCall);
        }
    }

    private void collectSql(String query, int line, boolean jpql, Set<Access> data) {
        var matcher = SQL.matcher(query);
        while (matcher.find()) {
            String operation = matcher.group(1).split("\\s+")[0].toUpperCase(Locale.ROOT);
            String target = matcher.group(2);
            if (operation.equals("UPDATE") && Set.of("SET", "SKIP", "NOWAIT").contains(target.toUpperCase(Locale.ROOT))) {
                continue;
            }
            if (operation.equals("JOIN") || operation.equals("FROM")) {
                operation = "SELECT";
            }
            if (operation.equals("EXEC")) {
                operation = "CALL";
            }
            data.add(new Access(jpql ? "JPQL " + operation : operation, target, line));
        }
    }

    List<Method> resolve() {
        Set<String> methodKeys = new HashSet<>();
        for (Method fact : facts) {
            if (!duplicateNames.contains(fact.owner())) {
                methodKeys.add(fact.owner() + "." + fact.method());
            }
        }
        return facts.stream().map(fact -> resolveMethod(fact, methodKeys)).toList();
    }

    private Method resolveMethod(Method fact, Set<String> methodKeys) {
        Set<Access> data = new LinkedHashSet<>();
        for (Access access : fact.data()) {
            if (access.operation().startsWith("JPQL ") && tables.containsKey(access.target())
                    && !duplicateNames.contains(access.target())) {
                data.add(new Access(access.operation().substring(5), tables.get(access.target()), access.line()));
            } else {
                data.add(access);
            }
        }
        // Inherited JpaRepository methods have no local declaration: show a candidate table.
        for (String call : fact.invokes()) {
            String repository = call.substring(0, call.lastIndexOf('.'));
            String entity = repositories.get(repository);
            if (entity != null && !duplicateNames.contains(repository) && !duplicateNames.contains(entity)
                    && tables.containsKey(entity) && !methodKeys.contains(call)) {
                data.add(new Access("JPA candidate", tables.get(entity), fact.line()));
            }
        }
        List<String> resolvedCalls = fact.invokes().stream().map(this::dispatch)
            .filter(methodKeys::contains).toList();
        return new Method(fact.owner(), fact.method(), fact.path(), fact.line(),
            fact.calls(), resolvedCalls, List.copyOf(data));
    }

    private String dispatch(String call) {
        int dot = call.lastIndexOf('.');
        String type = call.substring(0, dot);
        Set<String> candidates = implementations.getOrDefault(type, Set.of());
        if (duplicateNames.contains(type) || candidates.size() > 1) {
            return "";
        }
        return candidates.isEmpty() ? call : candidates.iterator().next() + call.substring(dot);
    }

    private int line(Node node) {
        return node.getBegin().orElseThrow().line;
    }

    private String attribute(AnnotationExpr annotation, String key) {
        if (annotation.isSingleMemberAnnotationExpr() && key.equals("value")) {
            return literal(annotation.asSingleMemberAnnotationExpr().getMemberValue());
        }
        if (!annotation.isNormalAnnotationExpr()) {
            return "";
        }
        return annotation.asNormalAnnotationExpr().getPairs().stream()
            .filter(pair -> pair.getNameAsString().equals(key))
            .map(pair -> literal(pair.getValue())).findFirst().orElse("");
    }

    private String literal(Expression expression) {
        if (expression.isTextBlockLiteralExpr()) {
            return expression.asTextBlockLiteralExpr().asString();
        }
        return expression.isStringLiteralExpr() ? expression.asStringLiteralExpr().asString() : "";
    }
}
