/** Thrown when: Empty or wrong-format fields, totals that don't add up, or out-of-range numbers. */
public class InvalidInputException extends Exception {
    public InvalidInputException(String message) {
        super(message);
    }
}
