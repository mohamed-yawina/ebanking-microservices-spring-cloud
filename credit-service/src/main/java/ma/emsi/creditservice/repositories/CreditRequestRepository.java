package ma.emsi.creditservice.repositories;

import ma.emsi.creditservice.entities.CreditRequest;
import ma.emsi.creditservice.enums.CreditStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface CreditRequestRepository extends JpaRepository<CreditRequest, UUID>, JpaSpecificationExecutor<CreditRequest> {
    Optional<CreditRequest> findByReference(String reference);
    Optional<CreditRequest> findByReferenceAndCustomerId(String reference, Long customerId);
    Optional<CreditRequest> findByIdAndCustomerId(UUID id, Long customerId);
    Page<CreditRequest> findByCustomerId(Long customerId, Pageable pageable);
    Page<CreditRequest> findByStatus(CreditStatus status, Pageable pageable);
    Page<CreditRequest> findBySubmittedAtGreaterThanEqualAndSubmittedAtLessThan(Instant from, Instant to, Pageable pageable);
    Page<CreditRequest> findByCustomerIdAndSubmittedAtGreaterThanEqualAndSubmittedAtLessThan(
            Long customerId, Instant from, Instant to, Pageable pageable);
}
