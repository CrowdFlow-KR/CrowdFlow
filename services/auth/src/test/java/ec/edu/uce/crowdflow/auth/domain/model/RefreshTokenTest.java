package ec.edu.uce.crowdflow.auth.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RefreshTokenTest {

    private static final Instant NOW = Instant.parse("2026-11-30T10:00:00Z");
    private static final String HASH = "a".repeat(64);

    @Test
    void issuedTokenIsOpenUntilItExpires() {
        RefreshToken token = RefreshToken.issue(UUID.randomUUID(), HASH, NOW, Duration.ofDays(7));

        assertThat(token.revoked()).isFalse();
        assertThat(token.expiresAt()).isEqualTo(NOW.plus(Duration.ofDays(7)));
        assertThat(token.expiredAt(NOW.plus(Duration.ofDays(7)).minusSeconds(1))).isFalse();
        assertThat(token.expiredAt(NOW.plus(Duration.ofDays(7)))).isTrue();
    }

    @Test
    void revokeKeepsTheFirstRevocationTime() {
        RefreshToken token = RefreshToken.issue(UUID.randomUUID(), HASH, NOW, Duration.ofDays(7));

        RefreshToken revoked = token.revoke(NOW.plusSeconds(10));

        assertThat(revoked.revoked()).isTrue();
        assertThat(revoked.revoke(NOW.plusSeconds(99)).revokedAt()).isEqualTo(NOW.plusSeconds(10));
        assertThat(token.revoked()).isFalse(); // immutable
    }

    @Test
    void expiryMustBeAfterCreation() {
        assertThatThrownBy(() -> RefreshToken.issue(UUID.randomUUID(), HASH, NOW, Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
