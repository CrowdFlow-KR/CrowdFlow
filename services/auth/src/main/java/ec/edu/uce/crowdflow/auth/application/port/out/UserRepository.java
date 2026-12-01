package ec.edu.uce.crowdflow.auth.application.port.out;

import ec.edu.uce.crowdflow.auth.domain.model.User;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository {

    Optional<User> findByEmail(String email);

    Optional<User> findById(UUID id);

    List<User> findAll();

    boolean existsByEmail(String email);

    long count();

    User save(User user);
}
