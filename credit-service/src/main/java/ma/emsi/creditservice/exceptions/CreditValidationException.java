package ma.emsi.creditservice.exceptions;

public class CreditValidationException extends RuntimeException {
    public CreditValidationException(String message) {
        super(message);
    }
}
