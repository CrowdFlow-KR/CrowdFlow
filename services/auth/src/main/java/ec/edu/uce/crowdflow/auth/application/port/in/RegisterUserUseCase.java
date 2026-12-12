package ec.edu.uce.crowdflow.auth.application.port.in;

import ec.edu.uce.crowdflow.auth.domain.model.Role;
import ec.edu.uce.crowdflow.auth.domain.model.User;
import java.util.Set;

public interface RegisterUserUseCase {

    User register(RegisterUserCommand command);

    record RegisterUserCommand(String email, String password, String fullName, Set<Role> roles) {
    }
}
