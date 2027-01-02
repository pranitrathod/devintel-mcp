package devintel.config;

import devintel.service.CurrentUser;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
public class AuthenticatedUser implements CurrentUser {
  @Override
  public String username() {
    var user = SecurityContextHolder.getContext().getAuthentication();
    if (user == null || !user.isAuthenticated() || user instanceof AnonymousAuthenticationToken) {
      throw new AuthenticationCredentialsNotFoundException("Sign in to open a workspace.");
    }
    return user.getName();
  }
}
