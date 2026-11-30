package ec.edu.uce.crowdflow.auth.adapter.in.web;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import ec.edu.uce.crowdflow.auth.application.port.in.AuthenticateUserUseCase;
import ec.edu.uce.crowdflow.auth.application.port.in.RegisterUserUseCase;
import ec.edu.uce.crowdflow.auth.application.port.out.TokenIssuer.AccessToken;
import ec.edu.uce.crowdflow.auth.config.SecurityConfig;
import ec.edu.uce.crowdflow.auth.domain.exception.InvalidCredentialsException;
import ec.edu.uce.crowdflow.auth.domain.exception.UserAlreadyExistsException;
import ec.edu.uce.crowdflow.auth.domain.exception.WeakPasswordException;
import ec.edu.uce.crowdflow.auth.domain.model.Role;
import ec.edu.uce.crowdflow.auth.domain.model.User;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Web layer only: HTTP status codes, ProblemDetail bodies and role checks.
 * Use cases are mocked; the real SecurityConfig is loaded.
 */
@WebMvcTest(controllers = {AuthController.class, UserController.class, JwksController.class})
@Import(SecurityConfig.class)
class AuthWebTest {

    private static final String PROBLEM_JSON = MediaType.APPLICATION_PROBLEM_JSON_VALUE;

    @Autowired
    private MockMvc mvc;

    @MockBean
    private AuthenticateUserUseCase authenticateUser;

    @MockBean
    private RegisterUserUseCase registerUser;

    @MockBean
    private JwtDecoder jwtDecoder; // tokens are injected with jwt(), so the decoder is never called

    @TestConfiguration
    static class Keys {
        @Bean
        RSAKey rsaKey() throws Exception {
            return new RSAKeyGenerator(2048).keyID("test-key").keyUse(KeyUse.SIGNATURE).generate();
        }
    }

    @Test
    void loginReturnsBearerToken() throws Exception {
        given(authenticateUser.authenticate("ana@uce.edu.ec", "secret-123")).willReturn(new AccessToken("abc", 3600));

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ana@uce.edu.ec\",\"password\":\"secret-123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("abc"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(3600));
    }

    @Test
    void loginWithWrongCredentialsIs401Problem() throws Exception {
        given(authenticateUser.authenticate(any(), any())).willThrow(new InvalidCredentialsException());

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ana@uce.edu.ec\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentType(PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.detail").value("Invalid email or password"));
    }

    @Test
    void loginWithInvalidBodyIs400Problem() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void meWithoutTokenIs401() throws Exception {
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void meReturnsClaimsOfTheToken() throws Exception {
        mvc.perform(get("/api/auth/me").with(jwt().jwt(token -> token
                        .subject("user-1")
                        .claim("email", "ana@uce.edu.ec")
                        .claim("name", "Ana Torres")
                        .claim("roles", List.of("VIEWER")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("user-1"))
                .andExpect(jsonPath("$.email").value("ana@uce.edu.ec"))
                .andExpect(jsonPath("$.roles[0]").value("VIEWER"));
    }

    @Test
    void adminCreatesUser() throws Exception {
        User created = new User(java.util.UUID.randomUUID(), "op@uce.edu.ec", "hash", "Operator One",
                Set.of(Role.OPERATOR), true, Instant.parse("2026-11-30T10:00:00Z"));
        given(registerUser.register(any())).willReturn(created);

        mvc.perform(post("/api/auth/users").with(asRole("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content(newUser("op@uce.edu.ec", "secret-123")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("op@uce.edu.ec"))
                .andExpect(jsonPath("$.roles[0]").value("OPERATOR"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void viewerCannotCreateUsers() throws Exception {
        mvc.perform(post("/api/auth/users").with(asRole("VIEWER")).contentType(MediaType.APPLICATION_JSON)
                        .content(newUser("op@uce.edu.ec", "secret-123")))
                .andExpect(status().isForbidden());
    }

    @Test
    void duplicateEmailIs409Problem() throws Exception {
        given(registerUser.register(any())).willThrow(new UserAlreadyExistsException("op@uce.edu.ec"));

        mvc.perform(post("/api/auth/users").with(asRole("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content(newUser("op@uce.edu.ec", "secret-123")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("already exists")));
    }

    @Test
    void weakPasswordIs400Problem() throws Exception {
        given(registerUser.register(any())).willThrow(new WeakPasswordException(8));

        mvc.perform(post("/api/auth/users").with(asRole("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content(newUser("op@uce.edu.ec", "12345678")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString("at least 8")));
    }

    @Test
    void jwksIsPublicAndHasNoPrivatePart() throws Exception {
        mvc.perform(get("/.well-known/jwks.json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keys[0].kid").value("test-key"))
                .andExpect(jsonPath("$.keys[0].kty").value("RSA"))
                .andExpect(jsonPath("$.keys[0].n").exists())
                .andExpect(jsonPath("$.keys[0].d").doesNotExist());
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor asRole(String role) {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    private static String newUser(String email, String password) {
        return """
                {"email":"%s","password":"%s","fullName":"Operator One","roles":["OPERATOR"]}
                """.formatted(email, password);
    }
}
