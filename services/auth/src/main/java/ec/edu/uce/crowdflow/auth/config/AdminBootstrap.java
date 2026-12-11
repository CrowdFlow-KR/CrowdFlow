package ec.edu.uce.crowdflow.auth.config;

import ec.edu.uce.crowdflow.auth.application.port.in.RegisterUserUseCase;
import ec.edu.uce.crowdflow.auth.application.port.in.RegisterUserUseCase.RegisterUserCommand;
import ec.edu.uce.crowdflow.auth.application.port.out.UserRepository;
import ec.edu.uce.crowdflow.auth.domain.model.Role;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/** Creates the first SUPER_ADMIN from environment variables when the user table is empty. */
@Component
class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final UserRepository users;
    private final RegisterUserUseCase registerUser;
    private final String email;
    private final String password;

    AdminBootstrap(UserRepository users, RegisterUserUseCase registerUser,
            @Value("${crowdflow.bootstrap-admin.email:}") String email,
            @Value("${crowdflow.bootstrap-admin.password:}") String password) {
        this.users = users;
        this.registerUser = registerUser;
        this.email = email;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (users.count() > 0) {
            return;
        }
        if (!StringUtils.hasText(email) || !StringUtils.hasText(password)) {
            log.warn("No users yet and no bootstrap admin configured (ADMIN_EMAIL / ADMIN_PASSWORD)");
            return;
        }
        registerUser.register(new RegisterUserCommand(email, password, "CrowdFlow Admin", Set.of(Role.SUPER_ADMIN)));
        log.info("Bootstrap admin {} created", email);
    }
}
