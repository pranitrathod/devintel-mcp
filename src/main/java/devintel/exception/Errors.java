package devintel.exception;

import org.slf4j.*;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;

@RestControllerAdvice
public class Errors {
  private static final Logger log = LoggerFactory.getLogger(Errors.class);

  @ExceptionHandler(Problem.class)
  ProblemDetail problem(Problem e) {
    return ProblemDetail.forStatusAndDetail(e.status, e.getMessage());
  }

  @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
  ProblemDetail invalid() {
    return ProblemDetail.forStatusAndDetail(
        HttpStatus.BAD_REQUEST,
        "Provide valid JSON with a non-empty question or path (up to 1000 characters).");
  }

  @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
  ProblemDetail oversized() {
    return ProblemDetail.forStatusAndDetail(
        HttpStatus.PAYLOAD_TOO_LARGE, "Upload a ZIP no larger than 50 MB.");
  }

  @ExceptionHandler(Exception.class)
  ProblemDetail unexpected(Exception e) {
    if (e instanceof org.springframework.web.ErrorResponse error
        && error.getStatusCode().is4xxClientError()) {
      String detail =
          switch (error.getStatusCode().value()) {
            case 404 -> "The requested resource was not found.";
            case 405 -> "This endpoint does not support the requested HTTP method.";
            case 415 -> "Use application/json for the request body.";
            default -> "Check the request format and headers.";
          };
      return ProblemDetail.forStatusAndDetail(error.getStatusCode(), detail);
    }
    log.atError().addKeyValue("type", e.getClass().getSimpleName()).log("Request failed");
    return ProblemDetail.forStatusAndDetail(
        HttpStatus.INTERNAL_SERVER_ERROR,
        "Internal processing failed. Check application logs and index database connectivity.");
  }
}
