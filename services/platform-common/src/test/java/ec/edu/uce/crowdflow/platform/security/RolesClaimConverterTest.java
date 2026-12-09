package ec.edu.uce.crowdflow.platform.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

class RolesClaimConverterTest {

    private final RolesClaimConverter converter = new RolesClaimConverter();

    @Test
    void readsTheFlatRolesClaimOfTheAuthService() {
        Jwt jwt = token(Map.of("roles", List.of("SUPER_ADMIN", "VENUE_ADMIN")));

        assertThat(names(jwt)).containsExactly("ROLE_SUPER_ADMIN", "ROLE_VENUE_ADMIN");
    }

    @Test
    void readsKeycloakRealmRolesAndDropsTheBuiltInOnes() {
        Jwt jwt = token(Map.of("realm_access", Map.of("roles",
                List.of("EMERGENCY_OPERATOR", "offline_access", "uma_authorization", "default-roles-crowdflow"))));

        assertThat(names(jwt)).containsExactly("ROLE_EMERGENCY_OPERATOR");
    }

    @Test
    void mergesBothFormatsWithoutDuplicates() {
        Jwt jwt = token(Map.of(
                "roles", List.of("VENUE_ADMIN"),
                "realm_access", Map.of("roles", List.of("VENUE_ADMIN", "SUPER_ADMIN"))));

        assertThat(names(jwt)).containsExactly("ROLE_VENUE_ADMIN", "ROLE_SUPER_ADMIN");
    }

    @Test
    void aTokenWithoutRolesHasNoAuthorities() {
        Jwt jwt = token(Map.of("realm_access", "not-an-object", "roles", "not-a-list"));

        assertThat(converter.convert(jwt)).isEmpty();
    }

    private List<String> names(Jwt jwt) {
        return converter.convert(jwt).stream().map(GrantedAuthority::getAuthority).toList();
    }

    private static Jwt token(Map<String, Object> claims) {
        Jwt.Builder builder = Jwt.withTokenValue("token").header("alg", "RS256").subject("user-1")
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(300));
        claims.forEach(builder::claim);
        return builder.build();
    }
}
