package devintel.controller;

import devintel.dto.request.Registration;
import devintel.exception.Problem;
import devintel.service.AccountService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/auth")
public class AccountController {
  private final AccountService accounts;

  public AccountController(AccountService accounts) {
    this.accounts = accounts;
  }

  @GetMapping("/csrf")
  public CsrfToken csrf(CsrfToken token) {
    return token;
  }

  @PostMapping("/register")
  @ResponseStatus(HttpStatus.CREATED)
  public void register(@Valid @RequestBody Registration input, BindingResult validation) {
    if (validation.hasErrors()) {
      throw new Problem(
          HttpStatus.BAD_REQUEST, "Check your username, password length and account code.");
    }
    accounts.register(input);
  }
}
