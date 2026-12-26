package ma.emsi.creditservice.security;

import ma.emsi.creditservice.services.CreditActor;
import ma.emsi.creditservice.services.CreditAdvisorContext;
import ma.emsi.creditservice.services.CreditCustomerContext;
import ma.emsi.creditservice.services.CustomerLookupService;
import ma.emsi.creditservice.enums.SubmissionChannel;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/** Derives the context from the authenticated JWT and the server-side Customer association. */
@Component
public class JwtCreditContextResolver implements CreditContextResolver {
    private final CustomerLookupService customers;

    public JwtCreditContextResolver(CustomerLookupService customers) {
        this.customers = customers;
    }

    @Override
    public CreditActor resolve() {
        JwtAuthenticationToken jwt = authenticatedJwt();
        if (hasRole(jwt, "ROLE_ADVISOR")) {
            return advisor(jwt);
        }
        if (hasRole(jwt, "ROLE_CLIENT")) {
            return customer();
        }
        throw new AccessDeniedException("Credit access denied");
    }

    @Override
    public CreditCustomerContext requireCustomer() {
        if (!hasRole(authenticatedJwt(), "ROLE_CLIENT")) {
            throw new AccessDeniedException("CLIENT role required");
        }
        return customer();
    }

    @Override
    public CreditAdvisorContext requireAdvisor() {
        JwtAuthenticationToken jwt = authenticatedJwt();
        if (!hasRole(jwt, "ROLE_ADVISOR")) {
            throw new AccessDeniedException("ADVISOR role required");
        }
        return advisor(jwt);
    }

    private CreditCustomerContext customer() {
        return new CreditCustomerContext(customers.getCurrentCustomerId(), SubmissionChannel.ANGULAR);
    }

    private static CreditAdvisorContext advisor(JwtAuthenticationToken jwt) {
        return new CreditAdvisorContext(jwt.getToken().getSubject());
    }

    private static boolean hasRole(JwtAuthenticationToken jwt, String role) {
        return jwt.getAuthorities().stream().anyMatch(authority -> role.equals(authority.getAuthority()));
    }

    private static JwtAuthenticationToken authenticatedJwt() {
        if (!(SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken jwt)
                || !jwt.isAuthenticated() || jwt.getToken().getSubject() == null || jwt.getToken().getSubject().isBlank()) {
            throw new AuthenticationCredentialsNotFoundException("Authenticated JWT required");
        }
        return jwt;
    }
}
