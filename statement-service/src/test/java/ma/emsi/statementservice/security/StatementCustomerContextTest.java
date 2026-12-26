package ma.emsi.statementservice.security;

import ma.emsi.statementservice.services.CustomerLookupService;
import org.junit.jupiter.api.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StatementCustomerContextTest {

    private CustomerLookupService customers;
    private StatementCustomerContext context;

    @BeforeEach
    void setup() {
        customers = mock(CustomerLookupService.class);
        context = new StatementCustomerContext(customers);
        when(customers.getCurrentCustomerId()).thenReturn(1L);
    }

    @AfterEach
    void cleanup() {
        SecurityContextHolder.clearContext();
    }

    private void authenticate(String role) {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "RS256")
                .subject("test-user")
                .build();

        SecurityContextHolder.getContext().setAuthentication(
                new JwtAuthenticationToken(jwt,
                        List.of(new SimpleGrantedAuthority(role))));
    }

    @Test
    void acceptsAuthenticatedCustomer() {
        authenticate("ROLE_CLIENT");
        assertEquals(1L, context.requireCustomerId());
    }

    @Test
    void acceptsOwner() {
        authenticate("ROLE_CLIENT");
        assertDoesNotThrow(() -> context.requireOwner(1L));
    }

    @Test
    void rejectsOtherCustomer() {
        authenticate("ROLE_CLIENT");
        assertThrows(AccessDeniedException.class,
                () -> context.requireOwner(2L));
    }

    @Test
    void rejectsNullOwner() {
        authenticate("ROLE_CLIENT");
        assertThrows(AccessDeniedException.class,
                () -> context.requireOwner(null));
    }

    @Test
    void rejectsAdvisor() {
        authenticate("ROLE_ADVISOR");
        assertThrows(AccessDeniedException.class,
                context::requireCustomerId);
        verifyNoInteractions(customers);
    }

    @Test
    void rejectsAnonymousUser() {
        assertThrows(AuthenticationCredentialsNotFoundException.class,
                context::requireCustomerId);
        verifyNoInteractions(customers);
    }

    @Test
    void rejectsUnknownRole() {
        authenticate("ROLE_UNKNOWN");
        assertThrows(AccessDeniedException.class,
                context::requireCustomerId);
        verifyNoInteractions(customers);
    }
}