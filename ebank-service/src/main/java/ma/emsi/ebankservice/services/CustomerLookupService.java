package ma.emsi.ebankservice.services;

import feign.FeignException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import lombok.RequiredArgsConstructor;
import ma.emsi.ebankservice.clients.CustomerRestClient;
import ma.emsi.ebankservice.models.Customer;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.function.Supplier;

@Service
@RequiredArgsConstructor
public class CustomerLookupService {

    private final CustomerRestClient customerRestClient;
    private final CircuitBreakerRegistry circuitBreakerRegistry;

    public Customer getCurrentCustomer() {
        return lookup(customerRestClient::getCurrentCustomer);
    }

    public Customer findCustomerById(Long customerId) {
        if (customerId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Invalid customer reference");
        }
        Customer customer = lookup(() -> customerRestClient.findCustomerById(customerId));
        if (!customerId.equals(customer.getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Invalid Customer Service response");
        }
        return customer;
    }

    private Customer lookup(Supplier<Customer> request) {
        try {
            Customer customer = circuitBreakerRegistry.circuitBreaker("customerService").executeSupplier(request);
            if (customer == null || customer.getId() == null || customer.getId() <= 0) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Invalid Customer Service response");
            }
            return customer;
        } catch (FeignException exception) {
            if (exception.status() == 401) {
                throw new OAuth2AuthenticationException(new OAuth2Error("invalid_token"));
            }
            if (exception.status() == 403) {
                throw new AccessDeniedException("Customer access denied");
            }
            if (exception.status() < 0 || exception.status() >= 500 || exception.status() == 429) {
                throw unavailable();
            }
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Customer Service lookup failed");
        } catch (CallNotPermittedException exception) {
            throw unavailable();
        }
    }

    private ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Customer Service unavailable");
    }
}
