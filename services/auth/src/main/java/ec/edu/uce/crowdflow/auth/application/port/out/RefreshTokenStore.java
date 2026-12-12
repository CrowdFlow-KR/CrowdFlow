package ec.edu.uce.crowdflow.auth.application.port.out;

import ec.edu.uce.crowdflow.auth.domain.model.RefreshToken;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface RefreshTokenStore {

    RefreshToken save(RefreshToken token);

    Optional<RefreshToken> findByHash(String tokenHash);

    /** Ends every open session of the user (reuse detected, or the user was disabled). */
    void revokeAllForUser(UUID userId, Instant now);
}
