package devintel.repository;

import devintel.entity.Account;
import java.util.Optional;
import org.springframework.data.repository.Repository;

public interface AccountRepository extends Repository<Account, Long> {
  Account saveAndFlush(Account account);

  Optional<Account> findByUsername(String username);
}
