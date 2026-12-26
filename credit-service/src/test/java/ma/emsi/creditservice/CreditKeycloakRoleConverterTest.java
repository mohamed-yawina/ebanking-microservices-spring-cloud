package ma.emsi.creditservice;

import ma.emsi.creditservice.security.KeycloakRoleConverter;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CreditKeycloakRoleConverterTest {
    private final KeycloakRoleConverter converter = new KeycloakRoleConverter();

    @Test
    void onlyBusinessRealmRolesAreMappedAndDuplicatesAreRemoved() {
        var jwt = base().claim("realm_access", Map.of("roles", List.of("CLIENT", "offline_access", "ADVISOR", "CLIENT", "ADMIN")))
                .claim("scope", "ADMIN").build();
        assertEquals(List.of("ROLE_CLIENT", "ROLE_ADVISOR"), converter.convert(jwt).stream().map(GrantedAuthority::getAuthority).toList());
    }

    @Test
    void missingMalformedAndClientResourceRolesGrantNothing() {
        assertTrue(converter.convert(base().claim("resource_access", Map.of("api", Map.of("roles", List.of("ADVISOR")))).build()).isEmpty());
        assertTrue(converter.convert(base().claim("realm_access", "invalid").build()).isEmpty());
        assertTrue(converter.convert(base().claim("realm_access", Map.of("roles", List.of("CLIENT", 1))).build()).isEmpty());
        assertTrue(converter.convert(base().claim("realm_access", Map.of("roles", List.of("unknown"))).build()).isEmpty());
    }

    private Jwt.Builder base() { return Jwt.withTokenValue("fixture").header("alg", "RS256").subject("fixture"); }
}
