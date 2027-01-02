package devintel.service.impl;

import devintel.dto.request.Registration;
import devintel.entity.Account;
import devintel.exception.Problem;
import devintel.repository.AccountRepository;
import devintel.service.AccountService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountServiceImpl implements AccountService {
  private final AccountRepository accounts;
  private final PasswordEncoder passwords;
  private final byte[] registrationCode;

  public AccountServiceImpl(
      AccountRepository accounts,
      PasswordEncoder passwords,
      @Value("${devintel.registration-code}") String code) {
    this.accounts = accounts;
    this.passwords = passwords;
    this.registrationCode = code.isBlank() ? new byte[0] : code.getBytes(StandardCharsets.UTF_8);
  }

  @Override
  @Transactional
  public void register(Registration registration) {
    byte[] supplied = registration.code().getBytes(StandardCharsets.UTF_8);
    if (registrationCode.length == 0 || !MessageDigest.isEqual(registrationCode, supplied)) {
      throw new Problem(HttpStatus.FORBIDDEN, "Check the account code in the DevIntel terminal.");
    }
    String username = normalize(registration.username());
    if (accounts.findByUsername(username).isPresent()) {
      throw new Problem(HttpStatus.CONFLICT, "This username is taken.");
    }
    try {
      // The database enforces uniqueness even for simultaneous registrations.
      accounts.saveAndFlush(new Account(username, passwords.encode(registration.password())));
    } catch (DataIntegrityViolationException duplicate) {
      throw new Problem(HttpStatus.CONFLICT, "This username is taken.");
    }
  }

  @Override
  public UserDetails loadUserByUsername(String username) {
    Account account =
        accounts
            .findByUsername(normalize(username))
            .orElseThrow(() -> new UsernameNotFoundException("Account not found"));
    return User.withUsername(account.username())
        .password(account.passwordHash())
        .roles("USER")
        .build();
  }

  private String normalize(String username) {
    return username.strip().toLowerCase(Locale.ROOT);
  }
}
