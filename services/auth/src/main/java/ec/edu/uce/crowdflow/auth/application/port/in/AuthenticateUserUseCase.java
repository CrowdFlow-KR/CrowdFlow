package ec.edu.uce.crowdflow.auth.application.port.in;

/** Login and session lifecycle (RF-01, RF-05). */
public interface AuthenticateUserUseCase {

    AuthTokens authenticate(String email, String password);

    /** Exchanges a refresh token for new tokens. The old refresh token stops working (rotation). */
    AuthTokens refresh(String refreshToken);

    /** Ends the session of this refresh token. Unknown tokens are ignored. */
    void logout(String refreshToken);

    record AuthTokens(String accessToken, long expiresInSeconds, String refreshToken, long refreshExpiresInSeconds) {
    }
}
