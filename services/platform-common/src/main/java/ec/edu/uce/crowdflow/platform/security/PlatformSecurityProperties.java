package ec.edu.uce.crowdflow.platform.security;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Security settings shared by every service.
 *
 * @param jwksUri        where the token signing keys are published (Keycloak realm or auth service)
 * @param issuer         expected {@code iss} claim; tokens from any other issuer are rejected
 * @param publicPaths    paths that need no token (health, OpenAPI), on top of the service's own
 * @param allowedOrigins browser origins allowed by CORS (web QA and PROD, localhost)
 */
@ConfigurationProperties(prefix = "crowdflow.security")
public record PlatformSecurityProperties(
        String jwksUri,
        String issuer,
        @DefaultValue({"/actuator/health/**", "/actuator/prometheus", "/v3/api-docs/**", "/swagger-ui/**",
                "/swagger-ui.html"}) List<String> publicPaths,
        @DefaultValue("http://localhost:5173") List<String> allowedOrigins) {
}
