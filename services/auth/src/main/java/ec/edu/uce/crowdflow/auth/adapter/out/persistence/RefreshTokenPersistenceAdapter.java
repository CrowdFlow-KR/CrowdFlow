package ec.edu.uce.crowdflow.auth.adapter.out.persistence;

import ec.edu.uce.crowdflow.auth.application.port.out.RefreshTokenStore;
import ec.edu.uce.crowdflow.auth.domain.model.RefreshToken;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
class RefreshTokenPersistenceAdapter implements RefreshTokenStore {

    private final SpringDataRefreshTokenRepository repository;

    RefreshTokenPersistenceAdapter(SpringDataRefreshTokenRepository repository) {
        this.repository = repository;
    }

    @Override
    public RefreshToken save(RefreshToken token) {
        return repository.save(new RefreshTokenEntity(token)).toDomain();
    }

    @Override
    public Optional<RefreshToken> findByHash(String tokenHash) {
        return repository.findByTokenHash(tokenHash).map(RefreshTokenEntity::toDomain);
    }

    @Override
    public void revokeAllForUser(UUID userId, Instant now) {
        repository.revokeAllForUser(userId, now);
    }
}
