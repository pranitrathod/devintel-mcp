package devintel.exception;

import java.util.UUID;
import org.slf4j.*;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionTimedOutException;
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

  @ExceptionHandler(PessimisticLockingFailureException.class)
  ProblemDetail busy() {
    return ProblemDetail.forStatusAndDetail(
        HttpStatus.CONFLICT, "Another operation is updating this workspace. Retry in a moment.");
  }

  @ExceptionHandler({
    DataAccessResourceFailureException.class,
    CannotCreateTransactionException.class,
    TransactionTimedOutException.class
  })
  ProblemDetail unavailable(Exception error) {
    return serverFailure(
        HttpStatus.SERVICE_UNAVAILABLE,
        error,
        "The workspace database is unavailable or timed out. Please retry.");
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
    return serverFailure(
        HttpStatus.INTERNAL_SERVER_ERROR, e, "DevIntel could not complete this request.");
  }

  private ProblemDetail serverFailure(HttpStatus status, Exception error, String message) {
    String reference = UUID.randomUUID().toString();
    // Exception messages can contain source code, SQL parameters or account details.
    var origin =
        java.util.Arrays.stream(error.getStackTrace())
            .filter(frame -> frame.getClassName().startsWith("devintel."))
            .findFirst()
            .map(StackTraceElement::toString)
            .orElse("framework");
    log.error(
        "Request failed reference={} type={} origin={}",
        reference,
        error.getClass().getSimpleName(),
        origin);
    var problem = ProblemDetail.forStatusAndDetail(status, message + " Reference " + reference);
    problem.setProperty("reference", reference);
    return problem;
  }
}
