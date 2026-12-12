package ec.edu.uce.crowdflow.auth.adapter.out.persistence;

import ec.edu.uce.crowdflow.auth.domain.model.RefreshToken;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "refresh_tokens")
class RefreshTokenEntity {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "token_hash", nullable = false, unique = true)
    private String tokenHash;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    protected RefreshTokenEntity() {
    }

    RefreshTokenEntity(RefreshToken token) {
        this.id = token.id();
        this.userId = token.userId();
        this.tokenHash = token.tokenHash();
        this.createdAt = token.createdAt();
        this.expiresAt = token.expiresAt();
        this.revokedAt = token.revokedAt();
    }

    RefreshToken toDomain() {
        return new RefreshToken(id, userId, tokenHash, createdAt, expiresAt, revokedAt);
    }
}
