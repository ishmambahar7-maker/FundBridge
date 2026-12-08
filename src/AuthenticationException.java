/** Thrown when: Wrong username or password, or a suspended account. */
public class AuthenticationException extends Exception {
    public AuthenticationException(String message) {
        super(message);
    }
}
