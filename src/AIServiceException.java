/** Thrown when: No API key, no internet, or a bad reply from the AI service. */
public class AIServiceException extends Exception {
    public AIServiceException(String message) {
        super(message);
    }
}
