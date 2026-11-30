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
 * Flyway creates the schema and the bootstrap admin is created on startup, as in production.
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
    void flywayAppliedTheMigrations() {
        Integer applied = jdbc.queryForObject(
                "SELECT count(*) FROM flyway_schema_history WHERE success AND version = '1'", Integer.class);

        assertThat(applied).isEqualTo(1);
    }

    @Test
    void adminLogsInAndGetsAnRs256TokenWithRoles() throws Exception {
        ResponseEntity<JsonNode> response = login(ADMIN_EMAIL, ADMIN_PASSWORD);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        String token = response.getBody().get("accessToken").asText();
        assertThat(response.getBody().get("tokenType").asText()).isEqualTo("Bearer");

        JsonNode header = decodePart(token, 0);
        JsonNode claims = decodePart(token, 1);
        assertThat(header.get("alg").asText()).isEqualTo("RS256");
        assertThat(header.get("kid").asText()).isEqualTo("crowdflow-auth-1");
        assertThat(claims.get("iss").asText()).isEqualTo("crowdflow-auth");
        assertThat(claims.get("email").asText()).isEqualTo(ADMIN_EMAIL);
        assertThat(claims.get("roles").get(0).asText()).isEqualTo("ADMIN");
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
    void adminCreatesViewerAndViewerCannotCreateUsers() {
        Map<String, Object> viewer = Map.of("email", "Viewer.One@crowdflow.test", "password", "viewer-pass-1",
                "fullName", "Viewer One", "roles", new String[] {"VIEWER"});

        ResponseEntity<JsonNode> created = http.postForEntity("/api/auth/users",
                new HttpEntity<>(viewer, bearer(adminToken())), JsonNode.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(created.getBody().get("email").asText()).isEqualTo("viewer.one@crowdflow.test");

        ResponseEntity<JsonNode> duplicate = http.postForEntity("/api/auth/users",
                new HttpEntity<>(viewer, bearer(adminToken())), JsonNode.class);
        assertThat(duplicate.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        String viewerToken = login("viewer.one@crowdflow.test", "viewer-pass-1").getBody().get("accessToken").asText();
        Map<String, Object> another = Map.of("email", "x@crowdflow.test", "password", "another-pass",
                "fullName", "X", "roles", new String[] {"ADMIN"});
        ResponseEntity<String> forbidden = http.postForEntity("/api/auth/users",
                new HttpEntity<>(another, bearer(viewerToken)), String.class);
        assertThat(forbidden.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void jwksPublishesOnlyThePublicKey() {
        ResponseEntity<JsonNode> response = http.getForEntity("/.well-known/jwks.json", JsonNode.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode key = response.getBody().get("keys").get(0);
        assertThat(key.get("kid").asText()).isEqualTo("crowdflow-auth-1");
        assertThat(key.get("kty").asText()).isEqualTo("RSA");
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
