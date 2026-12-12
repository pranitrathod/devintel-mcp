package io.devintel.aigateway;

import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.body.*;
import com.github.javaparser.ast.expr.*;
import java.util.*;
import java.util.regex.Pattern;

/** Static evidence only. Never serialize query literals or execute imported code. */
final class JavaEvidence {
    record Access(String operation,String target,int line) {}
    record Method(String owner,String method,String path,int line,List<String> calls,List<String> invokes,List<Access> data) {}
    private static final Pattern SQL=Pattern.compile("(?i)\\b(delete\\s+from|insert\\s+into|merge\\s+into|update|from|join|call|exec)\\s+([a-z_][a-z0-9_.$]*)");
    private static final Set<String> JDBC=Set.of("query","update","queryForList","queryForMap","queryForObject","execute","batchUpdate","prepareStatement","prepareCall","createNativeQuery","createQuery");

    private final Map<String,Set<String>> implementations=new HashMap<>();
    private final Map<String,String> tables=new HashMap<>();
    private final Map<String,String> repositories=new HashMap<>();
    private final Set<String> duplicates=new HashSet<>();
    private final Set<String> names=new HashSet<>();
    private final List<Method> facts=new ArrayList<>();

    private int line(Node node){return node.getBegin().orElseThrow().line;}

    private String attribute(AnnotationExpr annotation,String key){
        if(annotation.isSingleMemberAnnotationExpr() && key.equals("value"))
            return literal(annotation.asSingleMemberAnnotationExpr().getMemberValue());
        if(!annotation.isNormalAnnotationExpr()) return "";
        return annotation.asNormalAnnotationExpr().getPairs().stream().filter(p->p.getNameAsString().equals(key))
            .map(p->literal(p.getValue())).findFirst().orElse("");
    }

    private String literal(Expression expression){
        if(expression.isTextBlockLiteralExpr())return expression.asTextBlockLiteralExpr().asString();
        return expression.isStringLiteralExpr()?expression.asStringLiteralExpr().asString():"";
    }

    void index(TypeDeclaration<?> type,String path){
        String owner=type.getNameAsString();
        if(!names.add(owner))duplicates.add(owner);
        type.getAnnotationByName("Table").ifPresent(a->{
            String table=attribute(a,"name"),schema=attribute(a,"schema");
            if(!table.isBlank())tables.put(owner,schema.isBlank()?table:schema+"."+table);
            if(!table.isBlank())facts.add(new Method(owner,"@Table",path,line(a),List.of(),List.of(),
                List.of(new Access("ENTITY",tables.get(owner),line(a)))));
        });
        if(type instanceof ClassOrInterfaceDeclaration cls) {
            for(var contract:cls.getImplementedTypes())
                implementations.computeIfAbsent(contract.getNameAsString(),ignored->new HashSet<>()).add(owner);
            for(var base:cls.getExtendedTypes()) if(base.getNameAsString().endsWith("Repository"))
                base.getTypeArguments().filter(args->!args.isEmpty()).ifPresent(args->repositories.put(owner,args.get(0).asString()));
        }
        Map<String,String> fields=new HashMap<>();
        for(var field:type.getFields())for(var v:field.getVariables())fields.put(v.getNameAsString(),v.getType().asString());
        for(var method:type.getMethods()){
            Set<String> calls=new LinkedHashSet<>(),invokes=new LinkedHashSet<>();
            Set<Access> data=new LinkedHashSet<>();
            for(var annotation:method.getAnnotations()){
                if(annotation.getNameAsString().equals("Query"))
                    sql(attribute(annotation,"value"),line(annotation),!annotation.toString().matches("(?s).*nativeQuery\\s*=\\s*true.*"),data);
                if(annotation.getNameAsString().equals("Procedure")){
                    String proc=attribute(annotation,"procedureName");
                    if(proc.isBlank())proc=attribute(annotation,"value");
                    if(!proc.isBlank())data.add(new Access("CALL",proc,line(annotation)));
                }
            }
            for(var call:method.findAll(MethodCallExpr.class)){
                String name=call.getNameAsString();
                String scope=call.getScope().filter(x->x.isNameExpr()||x.isThisExpr()||x.isFieldAccessExpr())
                    .map(Object::toString).orElse(call.getScope().isEmpty()?"this":"");
                if(scope.startsWith("this."))scope=scope.substring(5);
                if(!scope.isEmpty()&&scope.matches("[a-zA-Z0-9_$.]+")){
                    String target=scope.equals("this")?owner:fields.getOrDefault(scope,scope);
                    calls.add(target+"."+name);
                    if(fields.containsKey(scope)||scope.equals("this")||Character.isUpperCase(scope.charAt(0))) invokes.add(target+"."+name);
                }
                if(JDBC.contains(name)&&!call.getArguments().isEmpty())
                    sql(literal(call.getArgument(0)),line(call),name.equals("createQuery"),data);
            }
            facts.add(new Method(owner,method.getNameAsString(),path,line(method),calls.stream().limit(36).toList(),
                List.copyOf(invokes),List.copyOf(data)));
        }
    }

    private void sql(String query,int line,boolean jpql,Set<Access> out){
        var matcher=SQL.matcher(query);
        while(matcher.find()){
            String op=matcher.group(1).split("\\s")[0].toUpperCase(Locale.ROOT);
            String target=matcher.group(2);
            if(op.equals("UPDATE")&&Set.of("SET","SKIP","NOWAIT").contains(target.toUpperCase(Locale.ROOT)))continue;
            if(op.equals("JOIN")||op.equals("FROM"))op="SELECT";
            if(op.equals("EXEC"))op="CALL";
            out.add(new Access(jpql?"JPQL "+op:op,target,line));
        }
    }

    private String dispatch(String call) {
        int dot=call.lastIndexOf('.');
        String type=call.substring(0,dot);
        Set<String> candidates=implementations.getOrDefault(type, Set.of());
        if(duplicates.contains(type)||candidates.size()>1)return "";
        return candidates.isEmpty()?call:candidates.iterator().next()+call.substring(dot);
    }

    List<Method> resolve(){
        var keys=new HashSet<String>();
        for(var fact:facts)if(!duplicates.contains(fact.owner())) keys.add(fact.owner()+"."+fact.method());
        return facts.stream().map(f->{
            Set<Access> data=new LinkedHashSet<>();
            for(var a:f.data()){
                if(a.operation().startsWith("JPQL ")&&tables.containsKey(a.target())&&!duplicates.contains(a.target()))
                    data.add(new Access(a.operation().substring(5),tables.get(a.target()),a.line()));
                else data.add(a);
            }
            for(var call:f.invokes()){
                String repo=call.substring(0,call.lastIndexOf('.'));
                String entity=repositories.get(repo);
                if(entity!=null&&!duplicates.contains(repo)&&!duplicates.contains(entity)&&tables.containsKey(entity)&&!keys.contains(call))
                    data.add(new Access("JPA candidate",tables.get(entity),f.line()));
            }
            return new Method(f.owner(),f.method(),f.path(),f.line(),f.calls(),
                f.invokes().stream().map(this::dispatch).filter(keys::contains).toList(),List.copyOf(data));
        }).toList();
    }
}
