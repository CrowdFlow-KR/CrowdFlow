package ec.edu.uce.crowdflow.auth.domain.exception;

/** Unknown, expired, revoked or reused refresh token. The client must log in again. */
public class InvalidRefreshTokenException extends RuntimeException {

    public InvalidRefreshTokenException() {
        super("Invalid or expired session, please log in again");
    }
}
