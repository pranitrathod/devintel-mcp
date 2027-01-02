package devintel.exception;

import org.springframework.http.HttpStatus;

public class Problem extends RuntimeException {
  public final HttpStatus status;

  public Problem(String detail) {
    this(HttpStatus.UNPROCESSABLE_ENTITY, detail);
  }

  public Problem(HttpStatus status, String detail) {
    super(detail);
    this.status = status;
  }
}
