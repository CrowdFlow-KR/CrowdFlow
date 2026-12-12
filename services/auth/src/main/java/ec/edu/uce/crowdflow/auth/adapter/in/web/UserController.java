package ec.edu.uce.crowdflow.auth.adapter.in.web;

import ec.edu.uce.crowdflow.auth.adapter.in.web.AuthDtos.CreateUserRequest;
import ec.edu.uce.crowdflow.auth.adapter.in.web.AuthDtos.UpdateUserRequest;
import ec.edu.uce.crowdflow.auth.adapter.in.web.AuthDtos.UserResponse;
import ec.edu.uce.crowdflow.auth.application.port.in.ManageUsersUseCase;
import ec.edu.uce.crowdflow.auth.application.port.in.ManageUsersUseCase.UpdateUserCommand;
import ec.edu.uce.crowdflow.auth.application.port.in.RegisterUserUseCase;
import ec.edu.uce.crowdflow.auth.application.port.in.RegisterUserUseCase.RegisterUserCommand;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** User administration: SUPER_ADMIN only (RF-03). */
@RestController
@RequestMapping("/api/auth/users")
@PreAuthorize("hasRole('SUPER_ADMIN')")
class UserController {

    private final RegisterUserUseCase registerUser;
    private final ManageUsersUseCase manageUsers;

    UserController(RegisterUserUseCase registerUser, ManageUsersUseCase manageUsers) {
        this.registerUser = registerUser;
        this.manageUsers = manageUsers;
    }

    @Operation(summary = "List users")
    @GetMapping
    List<UserResponse> list() {
        return manageUsers.listUsers().stream().map(UserResponse::from).toList();
    }

    @Operation(summary = "Get a user")
    @GetMapping("/{userId}")
    UserResponse get(@PathVariable UUID userId) {
        return UserResponse.from(manageUsers.getUser(userId));
    }

    @Operation(summary = "Create a user")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    UserResponse create(@Valid @RequestBody CreateUserRequest request) {
        return UserResponse.from(registerUser.register(
                new RegisterUserCommand(request.email(), request.password(), request.fullName(), request.roles())));
    }

    @Operation(summary = "Edit name or roles, or enable/disable a user. Disabling closes every session")
    @PatchMapping("/{userId}")
    UserResponse update(@PathVariable UUID userId, @Valid @RequestBody UpdateUserRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        UpdateUserCommand command = new UpdateUserCommand(UUID.fromString(jwt.getSubject()), userId,
                request.fullName(), request.roles(), request.active());
        return UserResponse.from(manageUsers.updateUser(command));
    }
}
