package ma.emsi.creditservice.services;

import ma.emsi.creditservice.enums.SubmissionChannel;
import ma.emsi.creditservice.exceptions.CreditValidationException;

/** Internal context constructed by the future authenticated channel adapter after identity verification. */
public record CreditCustomerContext(Long customerId, SubmissionChannel channel) implements CreditActor {
    public CreditCustomerContext {
        if (customerId == null || customerId <= 0 || channel == null) {
            throw new CreditValidationException("Invalid verified customer context");
        }
    }
}
