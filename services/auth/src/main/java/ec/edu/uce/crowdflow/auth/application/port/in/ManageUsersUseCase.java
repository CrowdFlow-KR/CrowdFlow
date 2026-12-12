package ec.edu.uce.crowdflow.auth.application.port.in;

import ec.edu.uce.crowdflow.auth.domain.model.Role;
import ec.edu.uce.crowdflow.auth.domain.model.User;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** User administration by the Super Admin (RF-03). */
public interface ManageUsersUseCase {

    List<User> listUsers();

    User getUser(UUID userId);

    /** Changes name, roles or active flag. Null fields are left unchanged. */
    User updateUser(UpdateUserCommand command);

    /** actorId is the user making the change, used to prevent self-lockout. */
    record UpdateUserCommand(UUID actorId, UUID userId, String fullName, Set<Role> roles, Boolean active) {
    }
}
