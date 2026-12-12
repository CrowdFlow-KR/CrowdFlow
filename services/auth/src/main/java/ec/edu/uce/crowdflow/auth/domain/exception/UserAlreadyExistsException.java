package ec.edu.uce.crowdflow.auth.domain.exception;

public class UserAlreadyExistsException extends RuntimeException {

    public UserAlreadyExistsException(String email) {
        super("A user with email " + email + " already exists");
    }
}
