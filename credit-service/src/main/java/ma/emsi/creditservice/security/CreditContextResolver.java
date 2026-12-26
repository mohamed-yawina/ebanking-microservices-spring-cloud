package ma.emsi.creditservice.security;

import ma.emsi.creditservice.services.CreditActor;
import ma.emsi.creditservice.services.CreditAdvisorContext;
import ma.emsi.creditservice.services.CreditCustomerContext;
import org.springframework.security.access.AccessDeniedException;

/** Implementations resolve identity exclusively from the verified server security context. */
public interface CreditContextResolver {
    CreditActor resolve();

    default CreditCustomerContext requireCustomer() {
        if (resolve() instanceof CreditCustomerContext customer) {
            return customer;
        }
        throw new AccessDeniedException("CLIENT role required");
    }

    default CreditAdvisorContext requireAdvisor() {
        if (resolve() instanceof CreditAdvisorContext advisor) {
            return advisor;
        }
        throw new AccessDeniedException("ADVISOR role required");
    }
}
