package ec.edu.uce.crowdflow.auth.adapter.in.web;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import ec.edu.uce.crowdflow.auth.application.port.in.AuthenticateUserUseCase;
import ec.edu.uce.crowdflow.auth.application.port.in.AuthenticateUserUseCase.AuthTokens;
import ec.edu.uce.crowdflow.auth.application.port.in.ManageUsersUseCase;
import ec.edu.uce.crowdflow.auth.application.port.in.ManageUsersUseCase.UpdateUserCommand;
import ec.edu.uce.crowdflow.auth.application.port.in.RegisterUserUseCase;
import ec.edu.uce.crowdflow.auth.config.SecurityConfig;
import ec.edu.uce.crowdflow.auth.domain.exception.InvalidCredentialsException;
import ec.edu.uce.crowdflow.auth.domain.exception.InvalidRefreshTokenException;
import ec.edu.uce.crowdflow.auth.domain.exception.SelfLockoutException;
import ec.edu.uce.crowdflow.auth.domain.exception.UserAlreadyExistsException;
import ec.edu.uce.crowdflow.auth.domain.exception.UserNotFoundException;
import ec.edu.uce.crowdflow.auth.domain.exception.WeakPasswordException;
import ec.edu.uce.crowdflow.auth.domain.model.Role;
import ec.edu.uce.crowdflow.auth.domain.model.User;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Web layer only: HTTP status codes, ProblemDetail bodies, role checks and CORS.
 * Use cases are mocked; the real SecurityConfig is loaded.
 */
@WebMvcTest(controllers = {AuthController.class, UserController.class, JwksController.class})
@Import(SecurityConfig.class)
class AuthWebTest {

    private static final String PROBLEM_JSON = MediaType.APPLICATION_PROBLEM_JSON_VALUE;
    private static final UUID ADMIN_ID = UUID.randomUUID();
    private static final User OPERATOR = new User(UUID.randomUUID(), "op@uce.edu.ec", "hash", "Operator One",
            Set.of(Role.EMERGENCY_OPERATOR), true, Instant.parse("2026-11-30T10:00:00Z"));

    @Autowired
    private MockMvc mvc;

    @MockBean
    private AuthenticateUserUseCase auth;

    @MockBean
    private RegisterUserUseCase registerUser;

    @MockBean
    private ManageUsersUseCase manageUsers;

    @MockBean
    private JwtDecoder jwtDecoder; // tokens are injected with jwt(), so the decoder is never called

    @TestConfiguration
    static class Keys {
        @Bean
        RSAKey rsaKey() throws Exception {
            return new RSAKeyGenerator(2048).keyID("test-key").keyUse(KeyUse.SIGNATURE).generate();
        }
    }

    // ----- login, refresh, logout -----

    @Test
    void loginReturnsAccessAndRefreshTokens() throws Exception {
        given(auth.authenticate("ana@uce.edu.ec", "secret-123")).willReturn(new AuthTokens("abc", 900, "r1", 604800));

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ana@uce.edu.ec\",\"password\":\"secret-123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("abc"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(900))
                .andExpect(jsonPath("$.refreshToken").value("r1"))
                .andExpect(jsonPath("$.refreshExpiresIn").value(604800));
    }

    @Test
    void loginWithWrongCredentialsIs401Problem() throws Exception {
        given(auth.authenticate(any(), any())).willThrow(new InvalidCredentialsException());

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
                .andExpect(content().contentType(PROBLEM_JSON));
    }

    @Test
    void refreshIsPublicAndReturnsNewTokens() throws Exception {
        given(auth.refresh("r1")).willReturn(new AuthTokens("new-access", 900, "r2", 604800));

        mvc.perform(post("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"r1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("new-access"))
                .andExpect(jsonPath("$.refreshToken").value("r2"));
    }

    @Test
    void invalidRefreshTokenIs401Problem() throws Exception {
        given(auth.refresh("old")).willThrow(new InvalidRefreshTokenException());

        mvc.perform(post("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"old\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value(containsString("log in again")));
    }

    @Test
    void logoutIs204() throws Exception {
        mvc.perform(post("/api/auth/logout").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"r1\"}"))
                .andExpect(status().isNoContent());

        verify(auth).logout("r1");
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
                        .claim("roles", List.of("EMERGENCY_OPERATOR")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("user-1"))
                .andExpect(jsonPath("$.roles[0]").value("EMERGENCY_OPERATOR"));
    }

    // ----- users (SUPER_ADMIN) -----

    @Test
    void superAdminCreatesUser() throws Exception {
        given(registerUser.register(any())).willReturn(OPERATOR);

        mvc.perform(post("/api/auth/users").with(asRole("SUPER_ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content(newUser("op@uce.edu.ec", "secret-123")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("op@uce.edu.ec"))
                .andExpect(jsonPath("$.roles[0]").value("EMERGENCY_OPERATOR"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void otherRolesCannotManageUsers() throws Exception {
        for (String role : List.of("VENUE_ADMIN", "EMERGENCY_OPERATOR")) {
            mvc.perform(post("/api/auth/users").with(asRole(role)).contentType(MediaType.APPLICATION_JSON)
                            .content(newUser("op@uce.edu.ec", "secret-123")))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/api/auth/users").with(asRole(role))).andExpect(status().isForbidden());
        }
        verifyNoInteractions(registerUser, manageUsers);
    }

    @Test
    void unknownRoleIs400() throws Exception {
        mvc.perform(post("/api/auth/users").with(asRole("SUPER_ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@b.ec\",\"password\":\"secret-123\",\"fullName\":\"A\",\"roles\":[\"ADMIN\"]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void duplicateEmailIs409Problem() throws Exception {
        given(registerUser.register(any())).willThrow(new UserAlreadyExistsException("op@uce.edu.ec"));

        mvc.perform(post("/api/auth/users").with(asRole("SUPER_ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content(newUser("op@uce.edu.ec", "secret-123")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("already exists")));
    }

    @Test
    void weakPasswordIs400Problem() throws Exception {
        given(registerUser.register(any())).willThrow(new WeakPasswordException(8));

        mvc.perform(post("/api/auth/users").with(asRole("SUPER_ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content(newUser("op@uce.edu.ec", "12345678")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString("at least 8")));
    }

    @Test
    void superAdminListsUsers() throws Exception {
        given(manageUsers.listUsers()).willReturn(List.of(OPERATOR));

        mvc.perform(get("/api/auth/users").with(asRole("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].email").value("op@uce.edu.ec"));
    }

    @Test
    void superAdminDisablesUserAndTheActorComesFromTheToken() throws Exception {
        User disabled = OPERATOR.update(null, null, false);
        given(manageUsers.updateUser(new UpdateUserCommand(ADMIN_ID, OPERATOR.id(), null, null, false)))
                .willReturn(disabled);

        mvc.perform(patch("/api/auth/users/" + OPERATOR.id()).with(asSuperAdmin())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
    }

    @Test
    void selfLockoutIs422Problem() throws Exception {
        given(manageUsers.updateUser(any())).willThrow(new SelfLockoutException());

        mvc.perform(patch("/api/auth/users/" + ADMIN_ID).with(asSuperAdmin())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"active\":false}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentType(PROBLEM_JSON));
    }

    @Test
    void unknownUserIs404Problem() throws Exception {
        UUID id = UUID.randomUUID();
        given(manageUsers.getUser(id)).willThrow(new UserNotFoundException(id));

        mvc.perform(get("/api/auth/users/" + id).with(asRole("SUPER_ADMIN")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("User " + id + " not found"));
    }

    @Test
    void emptyRolesInUpdateIs400() throws Exception {
        mvc.perform(patch("/api/auth/users/" + OPERATOR.id()).with(asSuperAdmin())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"roles\":[]}"))
                .andExpect(status().isBadRequest());
    }

    // ----- JWKS and CORS -----

    @Test
    void jwksIsPublicAndHasNoPrivatePart() throws Exception {
        mvc.perform(get("/.well-known/jwks.json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keys[0].kid").value("test-key"))
                .andExpect(jsonPath("$.keys[0].d").doesNotExist());
    }

    @Test
    void corsAllowsTheAppsAndRejectsOtherOrigins() throws Exception {
        for (String origin : List.of("http://localhost:5173", "app://crowdflow", "https://localhost")) {
            mvc.perform(options("/api/auth/login")
                            .header(HttpHeaders.ORIGIN, origin)
                            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                    .andExpect(status().isOk())
                    .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, origin));
        }
        mvc.perform(options("/api/auth/login")
                        .header(HttpHeaders.ORIGIN, "https://evil.example")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isForbidden());
    }

    private static RequestPostProcessor asRole(String role) {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    private static RequestPostProcessor asSuperAdmin() {
        return jwt().jwt(token -> token.subject(ADMIN_ID.toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_SUPER_ADMIN"));
    }

    private static String newUser(String email, String password) {
        return """
                {"email":"%s","password":"%s","fullName":"Operator One","roles":["EMERGENCY_OPERATOR"]}
                """.formatted(email, password);
    }
}
