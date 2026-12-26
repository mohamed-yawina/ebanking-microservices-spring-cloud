package ma.emsi.statementservice.security;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Maps only the supported Keycloak realm roles to business authorities.
 */
public final class KeycloakRoleConverter implements Converter<Jwt, Collection<GrantedAuthority>> {

    private static final Set<String> BUSINESS_ROLES = Set.of("CLIENT", "ADVISOR");

    @Override
    public Collection<GrantedAuthority> convert(Jwt jwt) {
        Object realmAccess = jwt.getClaims().get("realm_access");
        if (!(realmAccess instanceof Map<?, ?> realmClaims)
                || !(realmClaims.get("roles") instanceof List<?> roles)
                || !roles.stream().allMatch(String.class::isInstance)) {
            return List.of();
        }

        return roles.stream()
                .map(String.class::cast)
                .filter(BUSINESS_ROLES::contains)
                .distinct()
                .<GrantedAuthority>map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                .toList();
    }
}
