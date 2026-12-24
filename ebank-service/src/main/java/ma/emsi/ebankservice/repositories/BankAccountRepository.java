
package ma.emsi.ebankservice.repositories;

import ma.emsi.ebankservice.entities.BankAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BankAccountRepository
        extends JpaRepository<BankAccount, String> {

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select a from BankAccount a where a.id = ?1")
    Optional<BankAccount> lockById(String id);

    List<BankAccount> findByCustomerId(Long customerId);
    Optional<BankAccount> findByIdAndCustomerId(String id, Long customerId);
}
