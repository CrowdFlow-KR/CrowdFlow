package ec.edu.uce.crowdflow.auth.adapter.in.web;

import ec.edu.uce.crowdflow.auth.adapter.in.web.AuthDtos.CurrentUserResponse;
import ec.edu.uce.crowdflow.auth.adapter.in.web.AuthDtos.LoginRequest;
import ec.edu.uce.crowdflow.auth.adapter.in.web.AuthDtos.TokenResponse;
import ec.edu.uce.crowdflow.auth.application.port.in.AuthenticateUserUseCase;
import ec.edu.uce.crowdflow.auth.application.port.out.TokenIssuer.AccessToken;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
class AuthController {

    private final AuthenticateUserUseCase authenticateUser;

    AuthController(AuthenticateUserUseCase authenticateUser) {
        this.authenticateUser = authenticateUser;
    }

    @Operation(summary = "Exchange email and password for a bearer access token")
    @PostMapping("/login")
    TokenResponse login(@Valid @RequestBody LoginRequest request) {
        AccessToken token = authenticateUser.authenticate(request.email(), request.password());
        return new TokenResponse(token.value(), "Bearer", token.expiresInSeconds());
    }

    @Operation(summary = "Who is calling, according to the bearer token")
    @GetMapping("/me")
    CurrentUserResponse me(@AuthenticationPrincipal Jwt jwt) {
        return new CurrentUserResponse(jwt.getSubject(), jwt.getClaimAsString("email"),
                jwt.getClaimAsString("name"), jwt.getClaimAsStringList("roles"));
    }
}
