package ma.emsi.customerservice.services;

import lombok.RequiredArgsConstructor;
import ma.emsi.customerservice.entities.Customer;
import ma.emsi.customerservice.repositories.CustomerRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Applies explicit, operator-supplied customer-to-subject mappings at startup. */
@Service
@RequiredArgsConstructor
public class CustomerIdentityProvisioning {

    private final CustomerRepository repository;

    @Transactional
    public void provision(String configuration) {
        if (!StringUtils.hasText(configuration)) {
            return;
        }

        for (Map.Entry<Long, String> association : parse(configuration).entrySet()) {
            Long id = association.getKey();
            String subject = association.getValue();
            Customer customer = repository.findById(id)
                    .orElseThrow(() -> new IllegalStateException("Identity association references an unknown customer ID"));

            if (customer.getKeycloakSubject() != null && !subject.equals(customer.getKeycloakSubject())) {
                throw new IllegalStateException("Customer already has a different identity association");
            }
            repository.findByKeycloakSubject(subject).ifPresent(owner -> {
                if (!id.equals(owner.getId())) {
                    throw new IllegalStateException("Identity is already associated with another customer");
                }
            });
            customer.setKeycloakSubject(subject);
        }
        repository.flush();
    }

    private Map<Long, String> parse(String configuration) {
        Map<Long, String> associations = new LinkedHashMap<>();
        Set<String> subjects = new HashSet<>();
        for (String entry : configuration.split(";", -1)) {
            String[] parts = entry.split("=", 2);
            if (parts.length != 2) {
                throw new IllegalArgumentException("Expected customerId=subject identity association");
            }
            long id;
            try {
                id = Long.parseLong(parts[0].strip());
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Invalid customer ID in identity association");
            }
            String subject = parts[1];
            if (id <= 0 || !StringUtils.hasText(subject) || subject.length() > 255
                    || !subject.equals(subject.strip())) {
                throw new IllegalArgumentException("Invalid customer ID or subject in identity association");
            }
            if (associations.putIfAbsent(id, subject) != null || !subjects.add(subject)) {
                throw new IllegalArgumentException("Duplicate customer ID or subject in identity associations");
            }
        }
        return associations;
    }
}
