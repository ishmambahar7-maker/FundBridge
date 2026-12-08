/** Thrown when: An investing rule is broken. The message names the rule. */
public class InvestmentLimitException extends Exception {
    public InvestmentLimitException(String message) {
        super(message);
    }
}
