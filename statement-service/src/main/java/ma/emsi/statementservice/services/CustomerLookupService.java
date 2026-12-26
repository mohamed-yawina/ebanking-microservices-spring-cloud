package ma.emsi.statementservice.services;

import feign.FeignException;
import ma.emsi.statementservice.clients.CustomerRestClient;
import ma.emsi.statementservice.exceptions.CustomerServiceUnavailableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.stereotype.Service;

@Service
public class CustomerLookupService {
    private final CustomerRestClient client;

    public CustomerLookupService(CustomerRestClient client) {
        this.client = client;
    }

    public Long getCurrentCustomerId() {
        try {
            var customer = client.getCurrentCustomer();
            if (customer == null || customer.id() == null || customer.id() <= 0) {
                throw new CustomerServiceUnavailableException();
            }
            return customer.id();
        } catch (FeignException exception) {
            if (exception.status() == 401) {
                throw new OAuth2AuthenticationException(new OAuth2Error("invalid_token"));
            }
            if (exception.status() == 403) {
                throw new AccessDeniedException("Customer access denied");
            }
            // Never propagate upstream error content, headers, or request credentials.
            throw new CustomerServiceUnavailableException();
        }
    }
}
