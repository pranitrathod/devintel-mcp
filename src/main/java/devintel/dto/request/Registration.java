package devintel.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record Registration(
    @Pattern(regexp = "[a-zA-Z0-9][a-zA-Z0-9_.-]{2,39}") @NotBlank String username,
    @NotBlank @Size(min = 12, max = 128) String password,
    @NotBlank @Size(max = 128) String code) {
  @Override
  public String toString() {
    return "Registration[redacted]";
  }
}
