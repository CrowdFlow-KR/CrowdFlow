package ec.edu.uce.crowdflow.auth.adapter.in.web;

import ec.edu.uce.crowdflow.auth.adapter.in.web.AuthDtos.CurrentUserResponse;
import ec.edu.uce.crowdflow.auth.adapter.in.web.AuthDtos.LoginRequest;
import ec.edu.uce.crowdflow.auth.adapter.in.web.AuthDtos.RefreshRequest;
import ec.edu.uce.crowdflow.auth.adapter.in.web.AuthDtos.TokenResponse;
import ec.edu.uce.crowdflow.auth.application.port.in.AuthenticateUserUseCase;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
class AuthController {

    private final AuthenticateUserUseCase auth;

    AuthController(AuthenticateUserUseCase auth) {
        this.auth = auth;
    }

    @Operation(summary = "Exchange email and password for an access token and a refresh token")
    @PostMapping("/login")
    TokenResponse login(@Valid @RequestBody LoginRequest request) {
        return TokenResponse.from(auth.authenticate(request.email(), request.password()));
    }

    @Operation(summary = "Exchange a refresh token for new tokens (the old refresh token stops working)")
    @PostMapping("/refresh")
    TokenResponse refresh(@Valid @RequestBody RefreshRequest request) {
        return TokenResponse.from(auth.refresh(request.refreshToken()));
    }

    @Operation(summary = "End the session of a refresh token")
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(@Valid @RequestBody RefreshRequest request) {
        auth.logout(request.refreshToken());
    }

    @Operation(summary = "Who is calling, according to the bearer token")
    @GetMapping("/me")
    CurrentUserResponse me(@AuthenticationPrincipal Jwt jwt) {
        return new CurrentUserResponse(jwt.getSubject(), jwt.getClaimAsString("email"),
                jwt.getClaimAsString("name"), jwt.getClaimAsStringList("roles"));
    }
}
