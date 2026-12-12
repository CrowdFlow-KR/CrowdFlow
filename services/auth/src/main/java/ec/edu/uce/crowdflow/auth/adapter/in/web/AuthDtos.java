package ec.edu.uce.crowdflow.auth.adapter.in.web;

import ec.edu.uce.crowdflow.auth.application.port.in.AuthenticateUserUseCase.AuthTokens;
import ec.edu.uce.crowdflow.auth.domain.model.Role;
import ec.edu.uce.crowdflow.auth.domain.model.User;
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

    record RefreshRequest(@NotBlank String refreshToken) {
    }

    record TokenResponse(String accessToken, String tokenType, long expiresIn, String refreshToken,
            long refreshExpiresIn) {
        static TokenResponse from(AuthTokens tokens) {
            return new TokenResponse(tokens.accessToken(), "Bearer", tokens.expiresInSeconds(),
                    tokens.refreshToken(), tokens.refreshExpiresInSeconds());
        }
    }

    record CurrentUserResponse(String id, String email, String name, List<String> roles) {
    }

    record CreateUserRequest(
            @NotBlank @Email String email,
            @NotBlank @Size(min = 8, max = 128) String password,
            @NotBlank @Size(max = 120) String fullName,
            @NotEmpty Set<Role> roles) {
    }

    /** Partial update: only the fields that are present change. */
    record UpdateUserRequest(
            @Size(min = 1, max = 120) String fullName,
            @Size(min = 1) Set<Role> roles,
            Boolean active) {
    }

    record UserResponse(UUID id, String email, String fullName, Set<Role> roles, boolean active, Instant createdAt) {
        static UserResponse from(User user) {
            return new UserResponse(user.id(), user.email(), user.fullName(), user.roles(), user.active(),
                    user.createdAt());
        }
    }
}
