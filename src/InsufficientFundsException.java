/** Thrown when: An investment is larger than the investor's available wallet balance. */
public class InsufficientFundsException extends Exception {
    public InsufficientFundsException(String message) {
        super(message);
    }
}
