package ec.edu.uce.crowdflow.auth.domain.exception;

public class WeakPasswordException extends RuntimeException {

    public WeakPasswordException(int minLength) {
        super("The password must have at least " + minLength + " characters");
    }
}
