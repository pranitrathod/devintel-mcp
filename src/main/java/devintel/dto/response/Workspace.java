package devintel.dto.response;

import java.util.Set;

public record Workspace(
    int declarations,
    String database,
    Set<String> tables,
    long revision,
    boolean assetExamples,
    String displayName) {}
