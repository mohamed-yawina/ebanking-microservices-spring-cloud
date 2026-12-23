package ma.emsi.creditservice.exceptions;

public class CreditConflictException extends RuntimeException {
    public CreditConflictException(String message) {
        super(message);
    }

    public CreditConflictException(String message, Throwable cause) {
        super(message, cause);
    }
}
