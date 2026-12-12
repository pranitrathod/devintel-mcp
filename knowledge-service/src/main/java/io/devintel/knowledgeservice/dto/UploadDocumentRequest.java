package io.devintel.knowledgeservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UploadDocumentRequest(
    @NotBlank(message = "Title is required")
    @Size(max = 200, message = "Title must not exceed 200 characters")
    String title,

    @NotBlank(message = "Document text is required")
    @Size(max = 50000, message = "Document text must not exceed 50000 characters")
    String text
) {}
