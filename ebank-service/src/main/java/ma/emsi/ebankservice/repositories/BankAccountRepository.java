
package ma.emsi.ebankservice.repositories;

import ma.emsi.ebankservice.entities.BankAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BankAccountRepository
        extends JpaRepository<BankAccount, String> {

    List<BankAccount> findByCustomerId(Long customerId);
    Optional<BankAccount> findByIdAndCustomerId(String id, Long customerId);
}
