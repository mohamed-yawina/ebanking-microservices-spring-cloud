package ma.emsi.creditservice.exceptions;

public class CustomerServiceUnavailableException extends RuntimeException {
    public CustomerServiceUnavailableException() {
        super("Customer Service unavailable");
    }
}
