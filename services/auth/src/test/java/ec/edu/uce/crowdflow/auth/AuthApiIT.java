package ec.edu.uce.crowdflow.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Base64;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Functional test: the whole service over HTTP against a real PostgreSQL (Testcontainers).
 * Flyway creates the schema and the bootstrap Super Admin is created on startup, as in production.
 */
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "crowdflow.bootstrap-admin.email=admin@crowdflow.test",
        "crowdflow.bootstrap-admin.password=admin-pass-123"
})
class AuthApiIT {

    private static final String ADMIN_EMAIL = "admin@crowdflow.test";
    private static final String ADMIN_PASSWORD = "admin-pass-123";

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16.4-alpine");

    @Autowired
    private TestRestTemplate http;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper json;

    @Test
    void flywayAppliedEveryMigration() {
        Integer applied = jdbc.queryForObject(
                "SELECT count(*) FROM flyway_schema_history WHERE success AND version IN ('1', '2')", Integer.class);

        assertThat(applied).isEqualTo(2);
    }

    @Test
    void superAdminLogsInAndGetsAnRs256TokenWithRoles() throws Exception {
        ResponseEntity<JsonNode> response = login(ADMIN_EMAIL, ADMIN_PASSWORD);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        String token = response.getBody().get("accessToken").asText();
        assertThat(response.getBody().get("refreshToken").asText()).isNotBlank();

        JsonNode header = decodePart(token, 0);
        JsonNode claims = decodePart(token, 1);
        assertThat(header.get("alg").asText()).isEqualTo("RS256");
        assertThat(header.get("kid").asText()).isEqualTo("crowdflow-auth-1");
        assertThat(claims.get("iss").asText()).isEqualTo("crowdflow-auth");
        assertThat(claims.get("roles").get(0).asText()).isEqualTo("SUPER_ADMIN");
    }

    @Test
    void wrongPasswordIs401() {
        ResponseEntity<JsonNode> response = login(ADMIN_EMAIL, "not-the-password");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(response.getBody().get("detail").asText()).isEqualTo("Invalid email or password");
    }

    @Test
    void meNeedsAToken() {
        assertThat(http.getForEntity("/api/auth/me", String.class).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);

        ResponseEntity<JsonNode> me = http.exchange("/api/auth/me", HttpMethod.GET,
                new HttpEntity<>(bearer(adminToken())), JsonNode.class);

        assertThat(me.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(me.getBody().get("email").asText()).isEqualTo(ADMIN_EMAIL);
    }

    @Test
    void refreshRotatesAndDetectsReuse() {
        String first = login(ADMIN_EMAIL, ADMIN_PASSWORD).getBody().get("refreshToken").asText();

        ResponseEntity<JsonNode> refreshed = refresh(first);
        assertThat(refreshed.getStatusCode()).isEqualTo(HttpStatus.OK);
        String second = refreshed.getBody().get("refreshToken").asText();
        assertThat(second).isNotEqualTo(first);

        // The first token was already used: reuse closes every session, including the second one.
        assertThat(refresh(first).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(refresh(second).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM refresh_tokens WHERE token_hash = ?", Integer.class,
                first)).isZero(); // only the hash is stored
    }

    @Test
    void logoutEndsTheSession() {
        String refreshToken = login(ADMIN_EMAIL, ADMIN_PASSWORD).getBody().get("refreshToken").asText();

        ResponseEntity<Void> logout = http.postForEntity("/api/auth/logout", Map.of("refreshToken", refreshToken),
                Void.class);

        assertThat(logout.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(refresh(refreshToken).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void superAdminManagesUsersAndOtherRolesCannot() {
        Map<String, Object> operator = Map.of("email", "Operator.One@crowdflow.test", "password", "operator-pass-1",
                "fullName", "Operator One", "roles", new String[] {"EMERGENCY_OPERATOR"});

        ResponseEntity<JsonNode> created = http.postForEntity("/api/auth/users",
                new HttpEntity<>(operator, bearer(adminToken())), JsonNode.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(created.getBody().get("email").asText()).isEqualTo("operator.one@crowdflow.test");
        String operatorId = created.getBody().get("id").asText();

        assertThat(http.postForEntity("/api/auth/users", new HttpEntity<>(operator, bearer(adminToken())),
                JsonNode.class).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        ResponseEntity<JsonNode> list = http.exchange("/api/auth/users", HttpMethod.GET,
                new HttpEntity<>(bearer(adminToken())), JsonNode.class);
        assertThat(list.getBody().findValuesAsText("email")).contains(ADMIN_EMAIL, "operator.one@crowdflow.test");

        String operatorToken = login("operator.one@crowdflow.test", "operator-pass-1").getBody()
                .get("accessToken").asText();
        assertThat(http.exchange("/api/auth/users", HttpMethod.GET, new HttpEntity<>(bearer(operatorToken)),
                String.class).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        // Promote to venue administrator, then disable: login and refresh stop working.
        String operatorRefresh = login("operator.one@crowdflow.test", "operator-pass-1").getBody()
                .get("refreshToken").asText();
        ResponseEntity<JsonNode> promoted = patch("/api/auth/users/" + operatorId,
                Map.of("roles", new String[] {"VENUE_ADMIN"}));
        assertThat(promoted.getBody().get("roles").get(0).asText()).isEqualTo("VENUE_ADMIN");

        ResponseEntity<JsonNode> disabled = patch("/api/auth/users/" + operatorId, Map.of("active", false));
        assertThat(disabled.getBody().get("active").asBoolean()).isFalse();
        assertThat(login("operator.one@crowdflow.test", "operator-pass-1").getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(refresh(operatorRefresh).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void superAdminCannotDisableThemselves() {
        String adminId = http.exchange("/api/auth/me", HttpMethod.GET, new HttpEntity<>(bearer(adminToken())),
                JsonNode.class).getBody().get("id").asText();

        ResponseEntity<JsonNode> response = patch("/api/auth/users/" + adminId, Map.of("active", false));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    }

    @Test
    void jwksPublishesOnlyThePublicKey() {
        ResponseEntity<JsonNode> response = http.getForEntity("/.well-known/jwks.json", JsonNode.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode key = response.getBody().get("keys").get(0);
        assertThat(key.get("kid").asText()).isEqualTo("crowdflow-auth-1");
        assertThat(key.has("d")).isFalse();
    }

    @Test
    void healthIsPublic() {
        assertThat(http.getForEntity("/actuator/health/readiness", String.class).getStatusCode())
                .isEqualTo(HttpStatus.OK);
    }

    private ResponseEntity<JsonNode> login(String email, String password) {
        return http.postForEntity("/api/auth/login", Map.of("email", email, "password", password), JsonNode.class);
    }

    private ResponseEntity<JsonNode> refresh(String refreshToken) {
        return http.postForEntity("/api/auth/refresh", Map.of("refreshToken", refreshToken), JsonNode.class);
    }

    private ResponseEntity<JsonNode> patch(String path, Map<String, Object> body) {
        return http.exchange(path, HttpMethod.PATCH, new HttpEntity<>(body, bearer(adminToken())), JsonNode.class);
    }

    private String adminToken() {
        return login(ADMIN_EMAIL, ADMIN_PASSWORD).getBody().get("accessToken").asText();
    }

    private static HttpHeaders bearer(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return headers;
    }

    private JsonNode decodePart(String jwt, int index) throws Exception {
        return json.readTree(Base64.getUrlDecoder().decode(jwt.split("\\.")[index]));
    }
}
