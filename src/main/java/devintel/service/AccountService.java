package devintel.service;

import devintel.dto.request.Registration;
import org.springframework.security.core.userdetails.UserDetailsService;

public interface AccountService extends UserDetailsService {
  void register(Registration registration);
}
