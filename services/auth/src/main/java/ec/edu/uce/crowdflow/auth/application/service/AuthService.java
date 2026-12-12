package ec.edu.uce.crowdflow.auth.application.service;

import ec.edu.uce.crowdflow.auth.application.port.in.AuthenticateUserUseCase;
import ec.edu.uce.crowdflow.auth.application.port.out.PasswordHasher;
import ec.edu.uce.crowdflow.auth.application.port.out.RefreshTokenStore;
import ec.edu.uce.crowdflow.auth.application.port.out.TokenIssuer;
import ec.edu.uce.crowdflow.auth.application.port.out.TokenIssuer.AccessToken;
import ec.edu.uce.crowdflow.auth.application.port.out.UserRepository;
import ec.edu.uce.crowdflow.auth.domain.exception.InvalidCredentialsException;
import ec.edu.uce.crowdflow.auth.domain.exception.InvalidRefreshTokenException;
import ec.edu.uce.crowdflow.auth.domain.model.RefreshToken;
import ec.edu.uce.crowdflow.auth.domain.model.User;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Login, refresh and logout. A session is a short access token plus a rotating refresh token. */
@Service
public class AuthService implements AuthenticateUserUseCase {

    private final UserRepository users;
    private final PasswordHasher passwordHasher;
    private final TokenIssuer tokenIssuer;
    private final RefreshTokenStore refreshTokens;
    private final Clock clock;
    private final Duration refreshTokenTtl;

    public AuthService(UserRepository users, PasswordHasher passwordHasher, TokenIssuer tokenIssuer,
            RefreshTokenStore refreshTokens, Clock clock,
            @Value("${crowdflow.jwt.refresh-token-ttl:P7D}") Duration refreshTokenTtl) {
        this.users = users;
        this.passwordHasher = passwordHasher;
        this.tokenIssuer = tokenIssuer;
        this.refreshTokens = refreshTokens;
        this.clock = clock;
        this.refreshTokenTtl = refreshTokenTtl;
    }

    @Override
    @Transactional
    public AuthTokens authenticate(String email, String password) {
        User user = users.findByEmail(User.normalizeEmail(email))
                .filter(User::active)
                .orElseThrow(InvalidCredentialsException::new);
        if (!passwordHasher.matches(password, user.passwordHash())) {
            throw new InvalidCredentialsException();
        }
        return startSession(user);
    }

    /**
     * Rotation with reuse detection: a refresh token works once. If an already used token comes
     * back, it was probably stolen, so every session of that user is closed.
     */
    @Override
    @Transactional(noRollbackFor = InvalidRefreshTokenException.class)
    public AuthTokens refresh(String refreshToken) {
        Instant now = clock.instant();
        RefreshToken stored = find(refreshToken);
        if (stored.revoked()) {
            refreshTokens.revokeAllForUser(stored.userId(), now);
            throw new InvalidRefreshTokenException();
        }
        if (stored.expiredAt(now)) {
            throw new InvalidRefreshTokenException();
        }
        User user = users.findById(stored.userId())
                .filter(User::active)
                .orElseThrow(InvalidRefreshTokenException::new);
        refreshTokens.save(stored.revoke(now));
        return startSession(user);
    }

    @Override
    @Transactional
    public void logout(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            return;
        }
        refreshTokens.findByHash(OpaqueTokens.hash(refreshToken))
                .ifPresent(token -> refreshTokens.save(token.revoke(clock.instant())));
    }

    private RefreshToken find(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new InvalidRefreshTokenException();
        }
        return refreshTokens.findByHash(OpaqueTokens.hash(refreshToken))
                .orElseThrow(InvalidRefreshTokenException::new);
    }

    private AuthTokens startSession(User user) {
        AccessToken access = tokenIssuer.issue(user);
        String refresh = OpaqueTokens.newToken();
        refreshTokens.save(RefreshToken.issue(user.id(), OpaqueTokens.hash(refresh), clock.instant(), refreshTokenTtl));
        return new AuthTokens(access.value(), access.expiresInSeconds(), refresh, refreshTokenTtl.toSeconds());
    }
}
