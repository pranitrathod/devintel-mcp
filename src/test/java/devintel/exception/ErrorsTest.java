package devintel.exception;

import static org.junit.jupiter.api.Assertions.*;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.CannotCreateTransactionException;

class ErrorsTest {
  private final Errors errors = new Errors();

  @Test
  void databaseAndUnexpectedErrorsReturnSafeReferences() {
    String privateDetails = "private query text";
    var unavailable = errors.unavailable(new CannotCreateTransactionException(privateDetails));
    var unexpected = errors.unexpected(new IllegalArgumentException(privateDetails));
    assertEquals(HttpStatus.SERVICE_UNAVAILABLE.value(), unavailable.getStatus());
    assertEquals(HttpStatus.INTERNAL_SERVER_ERROR.value(), unexpected.getStatus());
    for (var problem : java.util.List.of(unavailable, unexpected)) {
      String reference = problem.getProperties().get("reference").toString();
      assertDoesNotThrow(() -> UUID.fromString(reference));
      assertTrue(problem.getDetail().contains(reference));
      assertFalse(problem.toString().contains(privateDetails));
    }
  }

  @Test
  void aBusyWorkspaceCanBeRetried() {
    assertEquals(HttpStatus.CONFLICT.value(), errors.busy().getStatus());
  }
}
