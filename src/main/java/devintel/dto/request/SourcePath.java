package devintel.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SourcePath(@NotBlank @Size(max = 1000) String path) {}
