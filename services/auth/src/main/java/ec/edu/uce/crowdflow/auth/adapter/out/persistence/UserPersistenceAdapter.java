package ec.edu.uce.crowdflow.auth.adapter.out.persistence;

import ec.edu.uce.crowdflow.auth.application.port.out.UserRepository;
import ec.edu.uce.crowdflow.auth.domain.model.User;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
class UserPersistenceAdapter implements UserRepository {

    private final SpringDataUserRepository repository;

    UserPersistenceAdapter(SpringDataUserRepository repository) {
        this.repository = repository;
    }

    @Override
    public Optional<User> findByEmail(String email) {
        return repository.findByEmail(email).map(UserPersistenceAdapter::toDomain);
    }

    @Override
    public Optional<User> findById(UUID id) {
        return repository.findById(id).map(UserPersistenceAdapter::toDomain);
    }

    @Override
    public List<User> findAll() {
        return repository.findAll().stream().map(UserPersistenceAdapter::toDomain).toList();
    }

    @Override
    public boolean existsByEmail(String email) {
        return repository.existsByEmail(email);
    }

    @Override
    public long count() {
        return repository.count();
    }

    @Override
    public User save(User user) {
        UserEntity entity = new UserEntity(user.id(), user.email(), user.passwordHash(), user.fullName(),
                user.roles(), user.active(), user.createdAt());
        return toDomain(repository.save(entity));
    }

    private static User toDomain(UserEntity entity) {
        return new User(entity.getId(), entity.getEmail(), entity.getPasswordHash(), entity.getFullName(),
                entity.getRoles(), entity.isActive(), entity.getCreatedAt());
    }
}
