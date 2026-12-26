package ma.emsi.customerservice.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class KeycloakRoleConverterTest {

    private final KeycloakRoleConverter converter = new KeycloakRoleConverter();

    @Test
    void convertsClientRole() {
        assertThat(authorities(withRoles(List.of("CLIENT"))))
                .containsExactly("ROLE_CLIENT");
    }

    @Test
    void convertsAdvisorRole() {
        assertThat(authorities(withRoles(List.of("ADVISOR"))))
                .containsExactly("ROLE_ADVISOR");
    }

    @Test
    void convertsBothRoles() {
        assertThat(authorities(withRoles(List.of("CLIENT", "ADVISOR"))))
                .containsExactly("ROLE_CLIENT", "ROLE_ADVISOR");
    }

    @Test
    void ignoresTechnicalAndUnknownRoles() {
        assertThat(authorities(withRoles(List.of("default-roles-ebanking-realm",
                "offline_access", "uma_authorization", "ADMIN", "client", "ROLE_ADVISOR", "CLIENT"))))
                .containsExactly("ROLE_CLIENT");
    }

    @Test
    void returnsNoAuthoritiesForMissingOrNullClaims() {
        assertThat(authorities(jwt(Map.of()))).isEmpty();
        assertThat(authorities(jwt(Map.of("realm_access", Map.of())))).isEmpty();

        Map<String, Object> nullRealm = new HashMap<>();
        nullRealm.put("realm_access", null);
        assertThat(authorities(jwt(nullRealm))).isEmpty();

        Map<String, Object> nullRoles = new HashMap<>();
        nullRoles.put("roles", null);
        assertThat(authorities(jwt(Map.of("realm_access", nullRoles)))).isEmpty();
    }

    @Test
    void rejectsMalformedClaimsWithoutGrantingPrivileges() {
        assertThat(authorities(jwt(Map.of("realm_access", "CLIENT")))).isEmpty();
        assertThat(authorities(withRoles("CLIENT"))).isEmpty();
        assertThat(authorities(withRoles(Map.of("CLIENT", true)))).isEmpty();
        assertThat(authorities(withRoles(List.of("CLIENT", 42)))).isEmpty();
        assertThat(authorities(withRoles(Arrays.asList("ADVISOR", null)))).isEmpty();
    }

    @Test
    void removesDuplicateRoles() {
        assertThat(authorities(withRoles(List.of("CLIENT", "ADVISOR", "CLIENT", "ADVISOR"))))
                .containsExactly("ROLE_CLIENT", "ROLE_ADVISOR");
    }

    @Test
    void grantsNoDefaultRoleAndIgnoresOtherClaims() {
        assertThat(authorities(withRoles(List.of()))).isEmpty();
        assertThat(authorities(withRoles(List.of("offline_access", "UNKNOWN")))).isEmpty();
        assertThat(authorities(jwt(Map.of(
                "scope", "CLIENT ADVISOR",
                "roles", List.of("ADVISOR"),
                "resource_access", Map.of("ebanking-angular", Map.of("roles", List.of("CLIENT")))))))
                .isEmpty();
    }

    @Test
    void supportsJwtAuthenticationConverterWithSubjectAsPrincipal() {
        JwtAuthenticationConverter authenticationConverter = new JwtAuthenticationConverter();
        authenticationConverter.setJwtGrantedAuthoritiesConverter(converter);
        authenticationConverter.setPrincipalClaimName("sub");

        var authentication = authenticationConverter.convert(withRoles(List.of("CLIENT")));

        assertThat(authentication.getName()).isEqualTo("test-subject");
        assertThat(authentication.getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .contains("ROLE_CLIENT")
                .doesNotContain("ROLE_ADVISOR");
    }

    private List<String> authorities(Jwt jwt) {
        return converter.convert(jwt).stream()
                .map(GrantedAuthority::getAuthority)
                .toList();
    }

    private Jwt withRoles(Object roles) {
        return jwt(Map.of("realm_access", Map.of("roles", roles)));
    }

    private Jwt jwt(Map<String, Object> claims) {
        Map<String, Object> tokenClaims = new HashMap<>(claims);
        tokenClaims.put("sub", "test-subject");
        tokenClaims.put("preferred_username", "test-user");

        return new Jwt("test-token", null, null, Map.of("alg", "RS256"), tokenClaims);
    }
}
