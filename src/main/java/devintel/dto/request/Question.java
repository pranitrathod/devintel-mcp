package devintel.dto.request;

import jakarta.validation.constraints.*;

public record Question(@NotBlank @Size(max = 1000) String question) {}
