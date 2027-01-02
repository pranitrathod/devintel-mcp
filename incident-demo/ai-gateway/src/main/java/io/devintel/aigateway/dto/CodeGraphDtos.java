package io.devintel.aigateway.dto;

import java.util.List;

/** Static Java analysis results, not proof of runtime execution. */
public final class CodeGraphDtos {
    private CodeGraphDtos() {}

    public record Source(String path, String text) {}
    public record Route(String mapping, String method, int line, List<String> calls) {}
    public record Unit(String name, String path, List<String> dependencies,
                       List<Route> routes, List<String> methods) {}
    public record Access(String operation, String target, int line) {}
    public record Method(String owner, String method, String path, int line,
                         List<String> calls, List<String> invokes, List<Access> data) {}
    public record Graph(String repository, List<Unit> units, List<String> skipped,
                        List<Method> evidence) {}
}
