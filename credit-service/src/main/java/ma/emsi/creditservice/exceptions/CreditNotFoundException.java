package ma.emsi.creditservice.exceptions;

public class CreditNotFoundException extends RuntimeException {
    public CreditNotFoundException() {
        super("Credit request not found");
    }
}
