package ec.edu.uce.crowdflow.auth.application.service;

import ec.edu.uce.crowdflow.auth.application.port.out.PasswordHasher;
import ec.edu.uce.crowdflow.auth.application.port.out.RefreshTokenStore;
import ec.edu.uce.crowdflow.auth.application.port.out.TokenIssuer;
import ec.edu.uce.crowdflow.auth.application.port.out.UserEventPublisher;
import ec.edu.uce.crowdflow.auth.application.port.out.UserRepository;
import ec.edu.uce.crowdflow.auth.domain.model.RefreshToken;
import ec.edu.uce.crowdflow.auth.domain.model.User;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Test doubles for the outgoing ports: no Spring, no database. */
final class InMemoryAdapters {

    private InMemoryAdapters() {
    }

    static final PasswordHasher PLAIN_HASHER = new PasswordHasher() {
        @Override
        public String hash(String raw) {
            return "hashed:" + raw;
        }

        @Override
        public boolean matches(String raw, String hash) {
            return hash.equals("hashed:" + raw);
        }
    };

    static final TokenIssuer FAKE_ISSUER = user -> new TokenIssuer.AccessToken("access-for-" + user.email(), 900);

    static final class Users implements UserRepository {
        private final Map<UUID, User> byId = new HashMap<>();

        @Override
        public Optional<User> findByEmail(String email) {
            return byId.values().stream().filter(u -> u.email().equals(email)).findFirst();
        }

        @Override
        public Optional<User> findById(UUID id) {
            return Optional.ofNullable(byId.get(id));
        }

        @Override
        public List<User> findAll() {
            return new ArrayList<>(byId.values());
        }

        @Override
        public boolean existsByEmail(String email) {
            return findByEmail(email).isPresent();
        }

        @Override
        public long count() {
            return byId.size();
        }

        @Override
        public User save(User user) {
            byId.put(user.id(), user);
            return user;
        }
    }

    static final class RefreshTokens implements RefreshTokenStore {
        final Map<String, RefreshToken> byHash = new HashMap<>();

        @Override
        public RefreshToken save(RefreshToken token) {
            byHash.put(token.tokenHash(), token);
            return token;
        }

        @Override
        public Optional<RefreshToken> findByHash(String tokenHash) {
            return Optional.ofNullable(byHash.get(tokenHash));
        }

        @Override
        public void revokeAllForUser(UUID userId, Instant now) {
            byHash.replaceAll((hash, token) -> token.userId().equals(userId) ? token.revoke(now) : token);
        }

        long openSessions(UUID userId) {
            return byHash.values().stream().filter(t -> t.userId().equals(userId) && !t.revoked()).count();
        }
    }

    /** A clock the test can move forward. */
    /** Records the users announced through the event port. */
    static final class RecordingUserEvents implements UserEventPublisher {
        final List<User> registered = new ArrayList<>();

        @Override
        public void userRegistered(User user) {
            registered.add(user);
        }
    }

    static final class MutableClock extends Clock {
        private Instant now;

        MutableClock(Instant start) {
            this.now = start;
        }

        void advance(java.time.Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
