package ma.emsi.creditservice.services;

import ma.emsi.creditservice.exceptions.CreditValidationException;

/** Internal context constructed only after the future adapter verifies the ADVISOR identity and role. */
public record CreditAdvisorContext(String subject) implements CreditActor {
    public CreditAdvisorContext {
        if (subject == null || subject.isBlank() || subject.length() > 255) {
            throw new CreditValidationException("Invalid verified advisor context");
        }
    }
}
