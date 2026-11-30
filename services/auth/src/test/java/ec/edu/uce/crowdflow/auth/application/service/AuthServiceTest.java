package ec.edu.uce.crowdflow.auth.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.uce.crowdflow.auth.application.port.in.RegisterUserUseCase.RegisterUserCommand;
import ec.edu.uce.crowdflow.auth.application.port.out.PasswordHasher;
import ec.edu.uce.crowdflow.auth.application.port.out.TokenIssuer;
import ec.edu.uce.crowdflow.auth.application.port.out.UserRepository;
import ec.edu.uce.crowdflow.auth.domain.exception.InvalidCredentialsException;
import ec.edu.uce.crowdflow.auth.domain.exception.UserAlreadyExistsException;
import ec.edu.uce.crowdflow.auth.domain.exception.WeakPasswordException;
import ec.edu.uce.crowdflow.auth.domain.model.Role;
import ec.edu.uce.crowdflow.auth.domain.model.User;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Tests the use cases with in-memory adapters: no Spring, no database. */
class AuthServiceTest {

    private final InMemoryUsers users = new InMemoryUsers();
    private AuthService service;

    @BeforeEach
    void setUp() {
        PasswordHasher hasher = new PasswordHasher() {
            public String hash(String raw) {
                return "hashed:" + raw;
            }

            public boolean matches(String raw, String hash) {
                return hash.equals("hashed:" + raw);
            }
        };
        TokenIssuer issuer = user -> new TokenIssuer.AccessToken("token-for-" + user.email(), 3600);
        Clock clock = Clock.fixed(Instant.parse("2026-11-30T10:00:00Z"), ZoneOffset.UTC);
        service = new AuthService(users, hasher, issuer, clock);
    }

    @Test
    void registersUserWithNormalizedEmailAndHashedPassword() {
        User user = service.register(command(" Ana@UCE.edu.ec ", "secret-123"));

        assertThat(user.email()).isEqualTo("ana@uce.edu.ec");
        assertThat(user.passwordHash()).isEqualTo("hashed:secret-123");
        assertThat(user.roles()).containsExactly(Role.OPERATOR);
    }

    @Test
    void rejectsDuplicateEmail() {
        service.register(command("ana@uce.edu.ec", "secret-123"));

        assertThatThrownBy(() -> service.register(command("ANA@uce.edu.ec", "other-pass")))
                .isInstanceOf(UserAlreadyExistsException.class);
    }

    @Test
    void rejectsShortPassword() {
        assertThatThrownBy(() -> service.register(command("ana@uce.edu.ec", "short")))
                .isInstanceOf(WeakPasswordException.class);
    }

    @Test
    void issuesTokenForValidCredentials() {
        service.register(command("ana@uce.edu.ec", "secret-123"));

        TokenIssuer.AccessToken token = service.authenticate("ana@uce.edu.ec", "secret-123");

        assertThat(token.value()).isEqualTo("token-for-ana@uce.edu.ec");
    }

    @Test
    void rejectsWrongPasswordAndUnknownUserWithTheSameError() {
        service.register(command("ana@uce.edu.ec", "secret-123"));

        assertThatThrownBy(() -> service.authenticate("ana@uce.edu.ec", "wrong-pass"))
                .isInstanceOf(InvalidCredentialsException.class);
        assertThatThrownBy(() -> service.authenticate("nobody@uce.edu.ec", "secret-123"))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void rejectsMissingPassword() {
        assertThatThrownBy(() -> service.register(command("ana@uce.edu.ec", null)))
                .isInstanceOf(WeakPasswordException.class);
    }

    @Test
    void inactiveUserCannotLogIn() {
        User user = service.register(command("ana@uce.edu.ec", "secret-123"));
        users.save(new User(user.id(), user.email(), user.passwordHash(), user.fullName(), user.roles(), false,
                user.createdAt()));

        assertThatThrownBy(() -> service.authenticate("ana@uce.edu.ec", "secret-123"))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void loginEmailIsCaseInsensitive() {
        service.register(command("ana@uce.edu.ec", "secret-123"));

        assertThat(service.authenticate("  ANA@uce.edu.ec", "secret-123").value())
                .isEqualTo("token-for-ana@uce.edu.ec");
    }

    private static RegisterUserCommand command(String email, String password) {
        return new RegisterUserCommand(email, password, "Ana Torres", Set.of(Role.OPERATOR));
    }

    private static final class InMemoryUsers implements UserRepository {
        private final Map<String, User> byEmail = new HashMap<>();

        public Optional<User> findByEmail(String email) {
            return Optional.ofNullable(byEmail.get(email));
        }

        public boolean existsByEmail(String email) {
            return byEmail.containsKey(email);
        }

        public long count() {
            return byEmail.size();
        }

        public User save(User user) {
            byEmail.put(user.email(), user);
            return user;
        }
    }
}
