package ec.edu.uce.crowdflow.platform.security;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Turns the roles of an access token into Spring authorities ({@code ROLE_<name>}).
 *
 * <p>Reads both formats in use: the flat {@code roles} claim of the tokens issued by the auth service,
 * and {@code realm_access.roles} of Keycloak tokens. Keycloak's built-in realm roles
 * ({@code offline_access}, {@code uma_authorization}, {@code default-roles-*}) are ignored.
 */
public class RolesClaimConverter implements Converter<Jwt, Collection<GrantedAuthority>> {

    private static final String PREFIX = "ROLE_";

    @Override
    public Collection<GrantedAuthority> convert(Jwt jwt) {
        Set<String> roles = new LinkedHashSet<>(stringList(jwt.getClaim("roles")));
        Object realmAccess = jwt.getClaim("realm_access");
        if (realmAccess instanceof Map<?, ?> realm) {
            roles.addAll(stringList(realm.get("roles")));
        }
        return roles.stream()
                .filter(RolesClaimConverter::isApplicationRole)
                .<GrantedAuthority>map(role -> new SimpleGrantedAuthority(PREFIX + role))
                .toList();
    }

    private static boolean isApplicationRole(String role) {
        return !role.equals("offline_access") && !role.equals("uma_authorization")
                && !role.startsWith("default-roles-");
    }

    private static List<String> stringList(Object value) {
        if (value instanceof Collection<?> values) {
            return values.stream().filter(String.class::isInstance).map(String.class::cast).toList();
        }
        return List.of();
    }
}
