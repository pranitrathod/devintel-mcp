package devintel.dto.response;

public record ImportResult(
    int declarations,
    int files,
    int textFiles,
    int javaFallbacks,
    int skipped,
    boolean embeddingFailed) {}
