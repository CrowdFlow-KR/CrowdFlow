package ec.edu.uce.crowdflow.auth.adapter.in.web;

import ec.edu.uce.crowdflow.auth.domain.model.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

final class AuthDtos {

    private AuthDtos() {
    }

    record LoginRequest(@NotBlank @Email String email, @NotBlank String password) {
    }

    record TokenResponse(String accessToken, String tokenType, long expiresIn) {
    }

    record CurrentUserResponse(String id, String email, String name, List<String> roles) {
    }

    record CreateUserRequest(
            @NotBlank @Email String email,
            @NotBlank @Size(min = 8, max = 128) String password,
            @NotBlank @Size(max = 120) String fullName,
            @NotEmpty Set<Role> roles) {
    }

    record UserResponse(UUID id, String email, String fullName, Set<Role> roles, boolean active, Instant createdAt) {
    }
}
