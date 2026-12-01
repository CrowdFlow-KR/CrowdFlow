package ec.edu.uce.crowdflow.auth.domain.model;

import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** A CrowdFlow user. Immutable; the password is only kept as a hash. */
public record User(
        UUID id,
        String email,
        String passwordHash,
        String fullName,
        Set<Role> roles,
        boolean active,
        Instant createdAt) {

    public User {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(passwordHash, "passwordHash");
        Objects.requireNonNull(createdAt, "createdAt");
        email = normalizeEmail(email);
        if (fullName == null || fullName.isBlank()) {
            throw new IllegalArgumentException("fullName is required");
        }
        if (roles == null || roles.isEmpty()) {
            throw new IllegalArgumentException("a user needs at least one role");
        }
        roles = Set.copyOf(roles);
    }

    public static User create(String email, String passwordHash, String fullName, Set<Role> roles, Instant now) {
        return new User(UUID.randomUUID(), email, passwordHash, fullName.trim(), roles, true, now);
    }

    /** Returns a copy with the given changes; a null argument keeps the current value. */
    public User update(String newFullName, Set<Role> newRoles, Boolean newActive) {
        return new User(id, email, passwordHash,
                newFullName == null ? fullName : newFullName.trim(),
                newRoles == null ? roles : newRoles,
                newActive == null ? active : newActive,
                createdAt);
    }

    public boolean hasRole(Role role) {
        return roles.contains(role);
    }

    public static String normalizeEmail(String email) {
        if (email == null || !email.contains("@")) {
            throw new IllegalArgumentException("a valid email is required");
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
