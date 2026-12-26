package ma.emsi.statementservice.security;

import ma.emsi.statementservice.services.CustomerLookupService;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

@Component
public class StatementCustomerContext {

    private final CustomerLookupService customers;

    public StatementCustomerContext(CustomerLookupService customers) {
        this.customers = customers;
    }

    public Long requireCustomerId() {

        if (!(SecurityContextHolder.getContext()
                .getAuthentication() instanceof JwtAuthenticationToken jwt)
                || !jwt.isAuthenticated()
                || jwt.getToken().getSubject() == null
                || jwt.getToken().getSubject().isBlank()) {

            throw new AuthenticationCredentialsNotFoundException(
                    "Authenticated JWT required");
        }

        boolean isClient = jwt.getAuthorities().stream()
                .anyMatch(a -> "ROLE_CLIENT".equals(a.getAuthority()));

        if (!isClient) {
            throw new AccessDeniedException("CLIENT role required");
        }

        return customers.getCurrentCustomerId();
    }

    public void requireOwner(Long ownerId) {

        Long customerId = requireCustomerId();

        if (ownerId == null || !customerId.equals(ownerId)) {
            throw new AccessDeniedException("Statement access denied");
        }
    }
}