package io.devintel.knowledgeservice.exception;

import jakarta.validation.ConstraintViolationException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.RestClientException;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(InvalidKnowledgeRequestException.class)
    public ResponseEntity<Object> invalidRequest(InvalidKnowledgeRequestException ex, WebRequest request) {
        return failure(ex, HttpStatus.BAD_REQUEST, "INVALID_REQUEST", ex.getMessage(), request);
    }

    @ExceptionHandler(DocumentNotFoundException.class)
    public ResponseEntity<Object> notFound(DocumentNotFoundException ex, WebRequest request) {
        return failure(ex, HttpStatus.NOT_FOUND, "DOCUMENT_NOT_FOUND", ex.getMessage(), request);
    }

    @ExceptionHandler(EmbeddingUnavailableException.class)
    public ResponseEntity<Object> embeddingUnavailable(EmbeddingUnavailableException ex, WebRequest request) {
        return failure(ex, HttpStatus.SERVICE_UNAVAILABLE, "EMBEDDING_UNAVAILABLE",
            "The embedding model is temporarily unavailable. Try again later.", request);
    }
    @ExceptionHandler({IllegalArgumentException.class, ConstraintViolationException.class})
    public ResponseEntity<Object> invalidArgument(Exception ex, WebRequest request) {
        return failure(ex, HttpStatus.BAD_REQUEST, "INVALID_REQUEST",
            "Check the input fields and allowed limits.", request);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Object> conflict(DataIntegrityViolationException ex, WebRequest request) {
        return failure(ex, HttpStatus.CONFLICT, "DATA_CONFLICT",
            "The requested operation conflicts with stored data.", request);
    }

    @ExceptionHandler({DataAccessException.class, CannotCreateTransactionException.class})
    public ResponseEntity<Object> storageUnavailable(RuntimeException ex, WebRequest request) {
        return failure(ex, HttpStatus.SERVICE_UNAVAILABLE, "STORAGE_UNAVAILABLE",
            "Storage is temporarily unavailable. Try again later.", request);
    }

    @ExceptionHandler(RestClientException.class)
    public ResponseEntity<Object> dependencyUnavailable(RestClientException ex, WebRequest request) {
        return failure(ex, HttpStatus.BAD_GATEWAY, "UPSTREAM_FAILURE",
            "An upstream service could not complete the request.", request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> unexpected(Exception ex, WebRequest request) {
        return failure(ex, HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR",
            "An unexpected error occurred. Contact support with the request ID.", request);
    }

    private ResponseEntity<Object> failure(Exception ex, HttpStatus status, String code,
                                           String message, WebRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, message);
        problem.setProperty("code", code);
        return handleExceptionInternal(ex, problem, new HttpHeaders(), status, request);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ProblemDetail problem = body instanceof ProblemDetail detail
            ? detail : ProblemDetail.forStatusAndDetail(status, safeMessage(status.value()));

        if (ex instanceof MethodArgumentNotValidException validation) {
            Map<String, String> errors = new LinkedHashMap<>();
            validation.getBindingResult().getFieldErrors().forEach(error ->
                errors.putIfAbsent(error.getField(), error.getDefaultMessage()));
            problem.setDetail("One or more request fields are invalid.");
            problem.setProperty("code", "VALIDATION_FAILED");
            problem.setProperty("fieldErrors", errors);
        } else if (ex instanceof HttpMessageNotReadableException) {
            problem.setDetail("Request body is missing or contains invalid JSON or field types.");
            problem.setProperty("code", "MALFORMED_JSON");
        } else if (problem.getProperties() == null || !problem.getProperties().containsKey("code")) {
            // Framework exceptions can contain rejected input; never echo it.
            problem.setDetail(safeMessage(status.value()));
            problem.setProperty("code", statusCode(status.value()));
        }

        String requestId = UUID.randomUUID().toString();
        problem.setProperty("requestId", requestId);
        HttpHeaders responseHeaders = new HttpHeaders();
        responseHeaders.putAll(headers);
        responseHeaders.set("X-Request-Id", requestId);
        if (status.is5xxServerError()) {
            // Log the failure type and correlation ID without logging request bodies or secrets.
            logger.error("API failure requestId=" + requestId + " status=" + status.value()
                + " exception=" + ex.getClass().getSimpleName());
        }
        return super.handleExceptionInternal(ex, problem, responseHeaders, status, request);
    }

    private String statusCode(int status) {
        return switch (status) {
            case 400 -> "INVALID_REQUEST";
            case 401 -> "UNAUTHENTICATED";
            case 403 -> "FORBIDDEN";
            case 404 -> "NOT_FOUND";
            case 405 -> "METHOD_NOT_ALLOWED";
            case 409 -> "CONFLICT";
            case 413 -> "PAYLOAD_TOO_LARGE";
            case 415 -> "UNSUPPORTED_MEDIA_TYPE";
            case 422 -> "INSUFFICIENT_EVIDENCE";
            case 429 -> "TOO_MANY_REQUESTS";
            case 502 -> "UPSTREAM_FAILURE";
            case 503 -> "DEPENDENCY_UNAVAILABLE";
            case 504 -> "UPSTREAM_TIMEOUT";
            default -> status >= 500 ? "INTERNAL_ERROR" : "REQUEST_FAILED";
        };
    }

    private String safeMessage(int status) {
        return switch (status) {
            case 400 -> "Check the request parameters, JSON and allowed limits.";
            case 401 -> "Authentication is required.";
            case 403 -> "This operation is not permitted.";
            case 404 -> "The requested resource was not found.";
            case 405 -> "This HTTP method is not supported.";
            case 409 -> "The request conflicts with the current resource state.";
            case 413 -> "The request exceeds the allowed size.";
            case 415 -> "Use a supported request content type.";
            case 422 -> "No usable evidence was found for this request.";
            case 429 -> "Too many requests. Try again later.";
            case 502 -> "An upstream service could not complete the request.";
            case 503 -> "A required dependency is temporarily unavailable.";
            case 504 -> "An upstream service did not respond in time.";
            default -> "The request could not be completed.";
        };
    }
}
