package ec.edu.uce.crowdflow.auth.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.uce.crowdflow.auth.application.port.in.ManageUsersUseCase.UpdateUserCommand;
import ec.edu.uce.crowdflow.auth.application.port.in.RegisterUserUseCase.RegisterUserCommand;
import ec.edu.uce.crowdflow.auth.domain.exception.SelfLockoutException;
import ec.edu.uce.crowdflow.auth.domain.exception.UserAlreadyExistsException;
import ec.edu.uce.crowdflow.auth.domain.exception.UserNotFoundException;
import ec.edu.uce.crowdflow.auth.domain.exception.WeakPasswordException;
import ec.edu.uce.crowdflow.auth.domain.model.RefreshToken;
import ec.edu.uce.crowdflow.auth.domain.model.Role;
import ec.edu.uce.crowdflow.auth.domain.model.User;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Creating, listing, editing and disabling users with in-memory adapters. */
class UserManagementServiceTest {

    private final InMemoryAdapters.Users users = new InMemoryAdapters.Users();
    private final InMemoryAdapters.RefreshTokens refreshTokens = new InMemoryAdapters.RefreshTokens();
    private final InMemoryAdapters.RecordingUserEvents events = new InMemoryAdapters.RecordingUserEvents();
    private final InMemoryAdapters.MutableClock clock =
            new InMemoryAdapters.MutableClock(Instant.parse("2026-11-30T10:00:00Z"));
    private UserManagementService service;
    private User admin;

    @BeforeEach
    void setUp() {
        service = new UserManagementService(users, InMemoryAdapters.PLAIN_HASHER, refreshTokens, events, clock);
        admin = service.register(command("admin@uce.edu.ec", "admin-pass", Role.SUPER_ADMIN));
    }

    @Test
    void registersUserWithNormalizedEmailAndHashedPassword() {
        User user = service.register(command(" Ana@UCE.edu.ec ", "secret-123", Role.VENUE_ADMIN));

        assertThat(user.email()).isEqualTo("ana@uce.edu.ec");
        assertThat(user.passwordHash()).isEqualTo("hashed:secret-123");
        assertThat(user.roles()).containsExactly(Role.VENUE_ADMIN);
    }

    @Test
    void announcesEveryRegisteredUser() {
        User ana = service.register(command("ana@uce.edu.ec", "secret-123", Role.VENUE_ADMIN));

        assertThat(events.registered).extracting(User::id).containsExactly(admin.id(), ana.id());
    }

    @Test
    void doesNotAnnounceARejectedRegistration() {
        events.registered.clear();

        assertThatThrownBy(() -> service.register(command("ADMIN@uce.edu.ec", "other-pass", Role.VENUE_ADMIN)))
                .isInstanceOf(UserAlreadyExistsException.class);
        assertThatThrownBy(() -> service.register(command("ana@uce.edu.ec", "short", Role.VENUE_ADMIN)))
                .isInstanceOf(WeakPasswordException.class);
        assertThat(events.registered).isEmpty();
    }

    @Test
    void rejectsDuplicateEmail() {
        service.register(command("ana@uce.edu.ec", "secret-123", Role.VENUE_ADMIN));

        assertThatThrownBy(() -> service.register(command("ANA@uce.edu.ec", "other-pass", Role.VENUE_ADMIN)))
                .isInstanceOf(UserAlreadyExistsException.class);
    }

    @Test
    void rejectsShortOrMissingPassword() {
        assertThatThrownBy(() -> service.register(command("ana@uce.edu.ec", "short", Role.VENUE_ADMIN)))
                .isInstanceOf(WeakPasswordException.class);
        assertThatThrownBy(() -> service.register(command("ana@uce.edu.ec", null, Role.VENUE_ADMIN)))
                .isInstanceOf(WeakPasswordException.class);
    }

    @Test
    void listsUsersByEmail() {
        service.register(command("zoe@uce.edu.ec", "secret-123", Role.EMERGENCY_OPERATOR));
        service.register(command("bob@uce.edu.ec", "secret-123", Role.VENUE_ADMIN));

        assertThat(service.listUsers()).extracting(User::email)
                .containsExactly("admin@uce.edu.ec", "bob@uce.edu.ec", "zoe@uce.edu.ec");
    }

    @Test
    void editsNameAndRolesAndKeepsTheRest() {
        User ana = service.register(command("ana@uce.edu.ec", "secret-123", Role.EMERGENCY_OPERATOR));

        User updated = service.updateUser(new UpdateUserCommand(admin.id(), ana.id(), " Ana María ",
                Set.of(Role.VENUE_ADMIN, Role.EMERGENCY_OPERATOR), null));

        assertThat(updated.fullName()).isEqualTo("Ana María");
        assertThat(updated.roles()).containsExactlyInAnyOrder(Role.VENUE_ADMIN, Role.EMERGENCY_OPERATOR);
        assertThat(updated.active()).isTrue();
        assertThat(updated.email()).isEqualTo("ana@uce.edu.ec");
        assertThat(service.getUser(ana.id())).isEqualTo(updated);
    }

    @Test
    void disablingAUserClosesTheirSessions() {
        User ana = service.register(command("ana@uce.edu.ec", "secret-123", Role.EMERGENCY_OPERATOR));
        refreshTokens.save(RefreshToken.issue(ana.id(), "h".repeat(64), clock.instant(), Duration.ofDays(7)));

        User disabled = service.updateUser(new UpdateUserCommand(admin.id(), ana.id(), null, null, false));

        assertThat(disabled.active()).isFalse();
        assertThat(refreshTokens.openSessions(ana.id())).isZero();
    }

    @Test
    void superAdminCannotLockThemselvesOut() {
        assertThatThrownBy(() -> service.updateUser(new UpdateUserCommand(admin.id(), admin.id(), null, null, false)))
                .isInstanceOf(SelfLockoutException.class);
        assertThatThrownBy(() -> service.updateUser(
                new UpdateUserCommand(admin.id(), admin.id(), null, Set.of(Role.VENUE_ADMIN), null)))
                .isInstanceOf(SelfLockoutException.class);

        assertThat(service.getUser(admin.id()).roles()).containsExactly(Role.SUPER_ADMIN);
    }

    @Test
    void superAdminCanRenameThemselves() {
        assertThat(service.updateUser(new UpdateUserCommand(admin.id(), admin.id(), "Main admin", null, null))
                .fullName()).isEqualTo("Main admin");
    }

    @Test
    void unknownUserIsNotFound() {
        UUID unknown = UUID.randomUUID();

        assertThatThrownBy(() -> service.getUser(unknown)).isInstanceOf(UserNotFoundException.class);
        assertThatThrownBy(() -> service.updateUser(new UpdateUserCommand(admin.id(), unknown, "x", null, null)))
                .isInstanceOf(UserNotFoundException.class);
    }

    private static RegisterUserCommand command(String email, String password, Role role) {
        return new RegisterUserCommand(email, password, "Ana Torres", Set.of(role));
    }
}
