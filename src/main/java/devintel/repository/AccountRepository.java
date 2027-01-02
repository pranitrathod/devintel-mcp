package devintel.repository;

import devintel.entity.Account;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface AccountRepository extends Repository<Account, Long> {
  Account saveAndFlush(Account account);

  Optional<Account> findByUsername(String username);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select account from Account account where account.username = :username")
  Optional<Account> findForUpdate(String username);
}
