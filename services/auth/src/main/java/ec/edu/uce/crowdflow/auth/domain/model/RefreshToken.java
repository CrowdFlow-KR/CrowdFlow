package ec.edu.uce.crowdflow.auth.domain.model;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * A long-lived session credential. Only the SHA-256 hash of the token is kept, so a leaked
 * database does not give working tokens. Each use replaces it with a new one (rotation).
 */
public record RefreshToken(UUID id, UUID userId, String tokenHash, Instant createdAt, Instant expiresAt,
        Instant revokedAt) {

    public RefreshToken {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(userId, "userId");
        Objects.requireNonNull(tokenHash, "tokenHash");
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(expiresAt, "expiresAt");
        if (!expiresAt.isAfter(createdAt)) {
            throw new IllegalArgumentException("expiresAt must be after createdAt");
        }
    }

    public static RefreshToken issue(UUID userId, String tokenHash, Instant now, Duration ttl) {
        return new RefreshToken(UUID.randomUUID(), userId, tokenHash, now, now.plus(ttl), null);
    }

    public boolean revoked() {
        return revokedAt != null;
    }

    public boolean expiredAt(Instant now) {
        return !now.isBefore(expiresAt);
    }

    public RefreshToken revoke(Instant now) {
        return revoked() ? this : new RefreshToken(id, userId, tokenHash, createdAt, expiresAt, now);
    }
}
