package ec.edu.uce.crowdflow.auth.adapter.in.web;

import ec.edu.uce.crowdflow.auth.adapter.in.web.AuthDtos.CreateUserRequest;
import ec.edu.uce.crowdflow.auth.adapter.in.web.AuthDtos.UserResponse;
import ec.edu.uce.crowdflow.auth.application.port.in.RegisterUserUseCase;
import ec.edu.uce.crowdflow.auth.application.port.in.RegisterUserUseCase.RegisterUserCommand;
import ec.edu.uce.crowdflow.auth.domain.model.User;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth/users")
class UserController {

    private final RegisterUserUseCase registerUser;

    UserController(RegisterUserUseCase registerUser) {
        this.registerUser = registerUser;
    }

    @Operation(summary = "Create a user (ADMIN only)")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    UserResponse create(@Valid @RequestBody CreateUserRequest request) {
        User user = registerUser.register(
                new RegisterUserCommand(request.email(), request.password(), request.fullName(), request.roles()));
        return new UserResponse(user.id(), user.email(), user.fullName(), user.roles(), user.active(),
                user.createdAt());
    }
}
