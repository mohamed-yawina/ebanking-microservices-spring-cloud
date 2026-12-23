
package ma.emsi.customerservice.web;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.RequiredArgsConstructor;
import ma.emsi.customerservice.entities.Customer;
import ma.emsi.customerservice.repositories.CustomerRepository;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/customers")
@RequiredArgsConstructor
public class CustomerRestController {

    private final CustomerRepository customerRepository;

    @GetMapping
    public List<Customer> getAllCustomers() {
        return customerRepository.findAll();
    }

    @GetMapping("/{id}")
    public Customer getCustomerById(@PathVariable Long id, JwtAuthenticationToken authentication) {
        if (authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADVISOR".equals(authority.getAuthority()))) {
            return findCustomer(id);
        }

        Customer customer = associatedCustomer(authentication);
        if (!customer.getId().equals(id)) {
            throw new AccessDeniedException("Customer access denied");
        }
        return customer;
    }

    @GetMapping("/me")
    public Customer getCurrentCustomer(JwtAuthenticationToken authentication) {
        return associatedCustomer(authentication);
    }

    @PostMapping
    public ResponseEntity<Customer> createCustomer(
            @RequestBody CustomerInput customer) {
        Customer savedCustomer = customerRepository.save(Customer.builder()
                .name(customer.name())
                .email(customer.email())
                .build());

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(savedCustomer);
    }

    @PutMapping("/{id}")
    public Customer updateCustomer(
            @PathVariable Long id,
            @RequestBody CustomerInput customer) {

        Customer existingCustomer = findCustomer(id);

        existingCustomer.setName(customer.name());
        existingCustomer.setEmail(customer.email());

        return customerRepository.save(existingCustomer);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteCustomer(
            @PathVariable Long id) {

        if (!customerRepository.existsById(id)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Customer not found"
            );
        }

        customerRepository.deleteById(id);

        return ResponseEntity.noContent().build();
    }

    private Customer associatedCustomer(JwtAuthenticationToken authentication) {
        String subject = authentication.getToken().getSubject();
        if (!StringUtils.hasText(subject)) {
            throw new AccessDeniedException("Customer access denied");
        }
        return customerRepository.findByKeycloakSubject(subject)
                .orElseThrow(() -> new AccessDeniedException("Customer access denied"));
    }

    private Customer findCustomer(Long id) {
        return customerRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Customer not found"));
    }

    @JsonIgnoreProperties({"id", "keycloakSubject"})
    public record CustomerInput(String name, String email) {
    }
}
