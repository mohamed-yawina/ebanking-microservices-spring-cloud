package ma.emsi.ebankservice.services;

import lombok.RequiredArgsConstructor;
import ma.emsi.ebankservice.entities.BankAccount;
import ma.emsi.ebankservice.models.BankAccountResponse;
import ma.emsi.ebankservice.models.Customer;
import ma.emsi.ebankservice.repositories.BankAccountRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
@RequiredArgsConstructor
public class BankAccountService {

    private final BankAccountRepository repository;
    private final CustomerLookupService customerLookupService;

    public BankAccount getAccountById(String id, JwtAuthenticationToken authentication) {
        if (isAdvisor(authentication)) {
            return findAccount(id);
        }
        Customer customer = currentCustomer(authentication);
        return findOwnedAccount(id, customer.getId());
    }

    public List<BankAccount> getAccountsByCustomer(Long customerId, JwtAuthenticationToken authentication) {
        if (isAdvisor(authentication)) {
            return repository.findByCustomerId(customerId);
        }
        Customer customer = currentCustomer(authentication);
        if (!customer.getId().equals(customerId)) {
            throw new AccessDeniedException("Bank account access denied");
        }
        return repository.findByCustomerId(customer.getId());
    }

    public BankAccountResponse getAccountDetails(String id, JwtAuthenticationToken authentication) {
        if (isAdvisor(authentication)) {
            BankAccount account = findAccount(id);
            Customer customer = customerLookupService.findCustomerById(account.getCustomerId());
            return buildResponse(account, customer);
        }
        Customer customer = currentCustomer(authentication);
        BankAccount account = findOwnedAccount(id, customer.getId());
        return buildResponse(account, customer);
    }

    private boolean isAdvisor(JwtAuthenticationToken authentication) {
        return hasRole(authentication, "ROLE_ADVISOR");
    }

    private Customer currentCustomer(JwtAuthenticationToken authentication) {
        if (!hasRole(authentication, "ROLE_CLIENT")) {
            throw new AccessDeniedException("Bank account access denied");
        }
        return customerLookupService.getCurrentCustomer();
    }

    private boolean hasRole(JwtAuthenticationToken authentication, String role) {
        return authentication != null && authentication.isAuthenticated()
                && authentication.getAuthorities().stream().anyMatch(authority -> role.equals(authority.getAuthority()));
    }

    private BankAccount findAccount(String id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Bank account not found"));
    }

    private BankAccount findOwnedAccount(String id, Long customerId) {
        // A missing account and another customer's account both return 403.
        return repository.findByIdAndCustomerId(id, customerId)
                .orElseThrow(() -> new AccessDeniedException("Bank account access denied"));
    }

    private BankAccountResponse buildResponse(BankAccount account, Customer customer) {
        return BankAccountResponse.builder()
                .id(account.getId())
                .balance(account.getBalance())
                .createdAt(account.getCreatedAt())
                .type(account.getType())
                .customerId(account.getCustomerId())
                .customer(customer)
                .build();
    }
}
