package ec.edu.uce.crowdflow.platform.security;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ec.edu.uce.crowdflow.platform.web.PlatformWebAutoConfiguration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** The shared resource-server setup, exercised through a tiny controller. */
@WebMvcTest(properties = {
        "crowdflow.security.jwks-uri=http://localhost:1/jwks",
        "crowdflow.security.issuer=http://keycloak/realms/crowdflow",
        "crowdflow.security.allowed-origins=https://qa.crowdflow.example"})
class PlatformSecurityWebTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void aRequestWithoutTokenIsRejected() throws Exception {
        mvc.perform(get("/api/things")).andExpect(status().isUnauthorized());
    }

    @Test
    void aKeycloakRealmRoleGrantsAccessToAProtectedMethod() throws Exception {
        mvc.perform(get("/api/admin").with(jwt().jwt(token -> token
                        .claim("realm_access", Map.of("roles", List.of("SUPER_ADMIN"))))
                        .authorities(new RolesClaimConverter())))
                .andExpect(status().isOk());
    }

    @Test
    void anotherRoleGetsForbidden() throws Exception {
        mvc.perform(get("/api/admin").with(jwt().jwt(token -> token
                        .claim("realm_access", Map.of("roles", List.of("EMERGENCY_OPERATOR"))))
                        .authorities(new RolesClaimConverter())))
                .andExpect(status().isForbidden());
    }

    @Test
    void healthAndMetricsArePublic() throws Exception {
        mvc.perform(get("/actuator/prometheus")).andExpect(status().isNotFound()); // public, just not mapped here
    }

    @Test
    void corsAllowsOnlyTheConfiguredOrigin() throws Exception {
        mvc.perform(options("/api/things")
                        .header(HttpHeaders.ORIGIN, "https://qa.crowdflow.example")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "https://qa.crowdflow.example"));

        mvc.perform(options("/api/things")
                        .header(HttpHeaders.ORIGIN, "https://evil.example")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isForbidden());
    }

    @Test
    void anIllegalArgumentBecomesAProblemDetail400() throws Exception {
        mvc.perform(get("/api/invalid").with(jwt()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("capacity must be greater than 0"));
    }

    @SpringBootConfiguration
    @ImportAutoConfiguration({PlatformSecurityAutoConfiguration.class, PlatformWebAutoConfiguration.class})
    @Import(TestController.class)
    static class TestApplication {
    }

    @RestController
    static class TestController {

        @GetMapping("/api/things")
        String things() {
            return "ok";
        }

        @GetMapping("/api/admin")
        @PreAuthorize("hasRole('SUPER_ADMIN')")
        String admin() {
            return "ok";
        }

        @GetMapping("/api/invalid")
        String invalid() {
            throw new IllegalArgumentException("capacity must be greater than 0");
        }
    }
}
