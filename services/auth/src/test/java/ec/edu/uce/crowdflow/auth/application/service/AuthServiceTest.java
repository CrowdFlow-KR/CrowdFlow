package ec.edu.uce.crowdflow.auth.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.uce.crowdflow.auth.application.port.in.AuthenticateUserUseCase.AuthTokens;
import ec.edu.uce.crowdflow.auth.domain.exception.InvalidCredentialsException;
import ec.edu.uce.crowdflow.auth.domain.exception.InvalidRefreshTokenException;
import ec.edu.uce.crowdflow.auth.domain.model.Role;
import ec.edu.uce.crowdflow.auth.domain.model.User;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Login, refresh and logout with in-memory adapters: no Spring, no database. */
class AuthServiceTest {

    private final InMemoryAdapters.Users users = new InMemoryAdapters.Users();
    private final InMemoryAdapters.RefreshTokens refreshTokens = new InMemoryAdapters.RefreshTokens();
    private final InMemoryAdapters.MutableClock clock =
            new InMemoryAdapters.MutableClock(Instant.parse("2026-11-30T10:00:00Z"));
    private AuthService auth;
    private User ana;

    @BeforeEach
    void setUp() {
        auth = new AuthService(users, InMemoryAdapters.PLAIN_HASHER, InMemoryAdapters.FAKE_ISSUER, refreshTokens,
                clock, Duration.ofDays(7));
        ana = users.save(User.create("ana@uce.edu.ec", "hashed:secret-123", "Ana Torres",
                Set.of(Role.EMERGENCY_OPERATOR), clock.instant()));
    }

    @Test
    void loginReturnsAccessAndRefreshTokens() {
        AuthTokens tokens = auth.authenticate("ana@uce.edu.ec", "secret-123");

        assertThat(tokens.accessToken()).isEqualTo("access-for-ana@uce.edu.ec");
        assertThat(tokens.refreshToken()).hasSizeGreaterThan(40);
        assertThat(tokens.refreshExpiresInSeconds()).isEqualTo(Duration.ofDays(7).toSeconds());
    }

    @Test
    void refreshTokenIsStoredOnlyAsHash() {
        AuthTokens tokens = auth.authenticate("ana@uce.edu.ec", "secret-123");

        assertThat(refreshTokens.byHash).hasSize(1).doesNotContainKey(tokens.refreshToken());
        assertThat(refreshTokens.byHash.keySet().iterator().next()).hasSize(64);
    }

    @Test
    void loginEmailIsCaseInsensitive() {
        assertThat(auth.authenticate("  ANA@uce.edu.ec", "secret-123").accessToken())
                .isEqualTo("access-for-ana@uce.edu.ec");
    }

    @Test
    void wrongPasswordAndUnknownUserGetTheSameError() {
        assertThatThrownBy(() -> auth.authenticate("ana@uce.edu.ec", "wrong-pass"))
                .isInstanceOf(InvalidCredentialsException.class);
        assertThatThrownBy(() -> auth.authenticate("nobody@uce.edu.ec", "secret-123"))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void disabledUserCannotLogIn() {
        users.save(ana.update(null, null, false));

        assertThatThrownBy(() -> auth.authenticate("ana@uce.edu.ec", "secret-123"))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void refreshRotatesTheToken() {
        AuthTokens first = auth.authenticate("ana@uce.edu.ec", "secret-123");

        AuthTokens second = auth.refresh(first.refreshToken());

        assertThat(second.refreshToken()).isNotEqualTo(first.refreshToken());
        assertThat(second.accessToken()).isEqualTo("access-for-ana@uce.edu.ec");
        assertThat(refreshTokens.openSessions(ana.id())).isEqualTo(1);
    }

    @Test
    void reusingAnOldRefreshTokenClosesEverySession() {
        AuthTokens first = auth.authenticate("ana@uce.edu.ec", "secret-123");
        AuthTokens second = auth.refresh(first.refreshToken());

        assertThatThrownBy(() -> auth.refresh(first.refreshToken())).isInstanceOf(InvalidRefreshTokenException.class);

        assertThat(refreshTokens.openSessions(ana.id())).isZero();
        assertThatThrownBy(() -> auth.refresh(second.refreshToken()))
                .isInstanceOf(InvalidRefreshTokenException.class);
    }

    @Test
    void expiredRefreshTokenIsRejected() {
        AuthTokens tokens = auth.authenticate("ana@uce.edu.ec", "secret-123");
        clock.advance(Duration.ofDays(7));

        assertThatThrownBy(() -> auth.refresh(tokens.refreshToken())).isInstanceOf(InvalidRefreshTokenException.class);
    }

    @Test
    void unknownOrBlankRefreshTokenIsRejected() {
        assertThatThrownBy(() -> auth.refresh("not-a-token")).isInstanceOf(InvalidRefreshTokenException.class);
        assertThatThrownBy(() -> auth.refresh(" ")).isInstanceOf(InvalidRefreshTokenException.class);
    }

    @Test
    void disabledUserCannotRefresh() {
        AuthTokens tokens = auth.authenticate("ana@uce.edu.ec", "secret-123");
        users.save(ana.update(null, null, false));

        assertThatThrownBy(() -> auth.refresh(tokens.refreshToken())).isInstanceOf(InvalidRefreshTokenException.class);
    }

    @Test
    void logoutEndsTheSession() {
        AuthTokens tokens = auth.authenticate("ana@uce.edu.ec", "secret-123");

        auth.logout(tokens.refreshToken());

        assertThat(refreshTokens.openSessions(ana.id())).isZero();
        assertThatThrownBy(() -> auth.refresh(tokens.refreshToken())).isInstanceOf(InvalidRefreshTokenException.class);
    }

    @Test
    void logoutIgnoresUnknownTokens() {
        auth.logout("unknown");
        auth.logout(null);

        assertThat(refreshTokens.byHash).isEmpty();
    }
}
