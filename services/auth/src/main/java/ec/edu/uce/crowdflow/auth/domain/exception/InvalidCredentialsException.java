package ec.edu.uce.crowdflow.auth.domain.exception;

/** Wrong email or password. The message never says which one, to avoid user enumeration. */
public class InvalidCredentialsException extends RuntimeException {

    public InvalidCredentialsException() {
        super("Invalid email or password");
    }
}
