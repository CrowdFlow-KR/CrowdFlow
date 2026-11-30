package ec.edu.uce.crowdflow.auth.application.service;

import ec.edu.uce.crowdflow.auth.application.port.in.AuthenticateUserUseCase;
import ec.edu.uce.crowdflow.auth.application.port.in.RegisterUserUseCase;
import ec.edu.uce.crowdflow.auth.application.port.out.PasswordHasher;
import ec.edu.uce.crowdflow.auth.application.port.out.TokenIssuer;
import ec.edu.uce.crowdflow.auth.application.port.out.TokenIssuer.AccessToken;
import ec.edu.uce.crowdflow.auth.application.port.out.UserRepository;
import ec.edu.uce.crowdflow.auth.domain.exception.InvalidCredentialsException;
import ec.edu.uce.crowdflow.auth.domain.exception.UserAlreadyExistsException;
import ec.edu.uce.crowdflow.auth.domain.exception.WeakPasswordException;
import ec.edu.uce.crowdflow.auth.domain.model.User;
import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService implements AuthenticateUserUseCase, RegisterUserUseCase {

    static final int MIN_PASSWORD_LENGTH = 8;

    private final UserRepository users;
    private final PasswordHasher passwordHasher;
    private final TokenIssuer tokenIssuer;
    private final Clock clock;

    public AuthService(UserRepository users, PasswordHasher passwordHasher, TokenIssuer tokenIssuer, Clock clock) {
        this.users = users;
        this.passwordHasher = passwordHasher;
        this.tokenIssuer = tokenIssuer;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public AccessToken authenticate(String email, String password) {
        User user = users.findByEmail(User.normalizeEmail(email))
                .filter(User::active)
                .orElseThrow(InvalidCredentialsException::new);
        if (!passwordHasher.matches(password, user.passwordHash())) {
            throw new InvalidCredentialsException();
        }
        return tokenIssuer.issue(user);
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
        return users.save(user);
    }
}
