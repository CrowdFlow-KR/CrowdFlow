package ec.edu.uce.crowdflow.auth.application.port.out;

import ec.edu.uce.crowdflow.auth.domain.model.User;
import java.util.Optional;

public interface UserRepository {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    long count();

    User save(User user);
}
