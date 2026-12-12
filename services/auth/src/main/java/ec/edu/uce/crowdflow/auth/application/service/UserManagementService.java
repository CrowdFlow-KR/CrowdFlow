package ec.edu.uce.crowdflow.auth.application.service;

import ec.edu.uce.crowdflow.auth.application.port.in.ManageUsersUseCase;
import ec.edu.uce.crowdflow.auth.application.port.in.RegisterUserUseCase;
import ec.edu.uce.crowdflow.auth.application.port.out.PasswordHasher;
import ec.edu.uce.crowdflow.auth.application.port.out.RefreshTokenStore;
import ec.edu.uce.crowdflow.auth.application.port.out.UserEventPublisher;
import ec.edu.uce.crowdflow.auth.application.port.out.UserRepository;
import ec.edu.uce.crowdflow.auth.domain.exception.SelfLockoutException;
import ec.edu.uce.crowdflow.auth.domain.exception.UserAlreadyExistsException;
import ec.edu.uce.crowdflow.auth.domain.exception.UserNotFoundException;
import ec.edu.uce.crowdflow.auth.domain.exception.WeakPasswordException;
import ec.edu.uce.crowdflow.auth.domain.model.Role;
import ec.edu.uce.crowdflow.auth.domain.model.User;
import java.time.Clock;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Creating, listing, editing and disabling users (RF-03). */
@Service
public class UserManagementService implements RegisterUserUseCase, ManageUsersUseCase {

    static final int MIN_PASSWORD_LENGTH = 8;

    private final UserRepository users;
    private final PasswordHasher passwordHasher;
    private final RefreshTokenStore refreshTokens;
    private final UserEventPublisher events;
    private final Clock clock;

    public UserManagementService(UserRepository users, PasswordHasher passwordHasher,
            RefreshTokenStore refreshTokens, UserEventPublisher events, Clock clock) {
        this.users = users;
        this.passwordHasher = passwordHasher;
        this.refreshTokens = refreshTokens;
        this.events = events;
        this.clock = clock;
    }

    @Override
    @Transactional
    public User register(RegisterUserCommand command) {
        String email = User.normalizeEmail(command.email());
        if (command.password() == null || command.password().length() < MIN_PASSWORD_LENGTH) {
            throw new WeakPasswordException(MIN_PASSWORD_LENGTH);
        }
        if (users.existsByEmail(email)) {
            throw new UserAlreadyExistsException(email);
        }
        User user = User.create(email, passwordHasher.hash(command.password()), command.fullName(),
                command.roles(), clock.instant());
        User saved = users.save(user);
        // Starts the onboarding workflow in n8n (WF3) once the transaction commits.
        events.userRegistered(saved);
        return saved;
    }

    @Override
    @Transactional(readOnly = true)
    public List<User> listUsers() {
        return users.findAll().stream().sorted(Comparator.comparing(User::email)).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public User getUser(UUID userId) {
        return users.findById(userId).orElseThrow(() -> new UserNotFoundException(userId));
    }

    @Override
    @Transactional
    public User updateUser(UpdateUserCommand command) {
        User current = getUser(command.userId());
        User updated = current.update(command.fullName(), command.roles(), command.active());
        boolean self = current.id().equals(command.actorId());
        if (self && (!updated.active() || !updated.hasRole(Role.SUPER_ADMIN))) {
            throw new SelfLockoutException();
        }
        if (current.active() && !updated.active()) {
            // A disabled user loses every open session at once.
            refreshTokens.revokeAllForUser(updated.id(), clock.instant());
        }
        return users.save(updated);
    }
}
