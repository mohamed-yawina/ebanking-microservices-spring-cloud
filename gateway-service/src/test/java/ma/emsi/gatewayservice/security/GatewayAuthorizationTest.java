package ma.emsi.gatewayservice.security;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import reactor.core.publisher.Mono;
import reactor.netty.DisposableServer;

import java.time.Instant;
import java.util.List;
import java.util.Map;

// These tests use a simulated decoder; authentication, authorization and routing are real.
@Import(GatewayAuthorizationTest.SimulatedJwtConfiguration.class)
class GatewayAuthorizationTest extends GatewaySecurityTestSupport {

    private static final DisposableServer UPSTREAM = startUpstream();
    private static final String ANGULAR_ORIGIN = "http://localhost:4200";

    @DynamicPropertySource
    static void routeProperties(DynamicPropertyRegistry registry) {
        registerUpstream(registry, UPSTREAM);
    }

    @AfterAll
    static void stopUpstream() {
        UPSTREAM.disposeNow();
    }

    @Test
    void healthIsPublic() {
        client.get().uri("/actuator/health").exchange().expectStatus().isOk();
    }

    @Test
    void missingTokenReturns401() {
        client.get().uri("/customers/1").exchange().expectStatus().isUnauthorized()
                .expectHeader().valueMatches(HttpHeaders.WWW_AUTHENTICATE, "Bearer.*");
    }

    @Test
    void invalidTokenReturns401() {
        client.get().uri("/accounts/1").headers(headers -> headers.setBearerAuth("invalid-token"))
                .exchange().expectStatus().isUnauthorized();
    }

    @ParameterizedTest
    @CsvSource({"GET,/customers", "GET,/accounts", "POST,/customers", "POST,/accounts",
            "PUT,/customers/1", "PUT,/accounts/1", "DELETE,/customers/1", "DELETE,/accounts/1"})
    void clientCannotListOrWrite(String method, String path) {
        client.method(HttpMethod.valueOf(method)).uri(path)
                .headers(headers -> headers.setBearerAuth("client-token"))
                .exchange().expectStatus().isForbidden();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/customers/1", "/customers/me", "/accounts/1", "/accounts/customer/1", "/accounts/1/details", "/chat"})
    void clientCanReadIndividualResources(String path) {
        client.get().uri(path).headers(headers -> headers.setBearerAuth("client-token"))
                .exchange().expectStatus().isOk().expectBody(String.class).isEqualTo("upstream");
    }

    @ParameterizedTest
    @CsvSource({"GET,/customers", "GET,/accounts", "GET,/customers/1", "GET,/accounts/1",
            "GET,/accounts/customer/1", "GET,/accounts/1/details", "POST,/customers", "POST,/accounts",
            "PUT,/customers/1", "PUT,/accounts/1", "DELETE,/customers/1", "DELETE,/accounts/1", "GET,/chat"})
    void advisorCanUseDeclaredRoutes(String method, String path) {
        client.method(HttpMethod.valueOf(method)).uri(path)
                .headers(headers -> headers.setBearerAuth("advisor-token"))
                .exchange().expectStatus().isOk().expectBody(String.class).isEqualTo("upstream");
    }

    @Test
    void unknownRoleIsForbidden() {
        client.get().uri("/customers/1").headers(headers -> headers.setBearerAuth("unknown-token"))
                .exchange().expectStatus().isForbidden();
    }

    @Test
    void onlyClientCanReadMe() {
        client.get().uri("/customers/me").headers(headers -> headers.setBearerAuth("advisor-token"))
                .exchange().expectStatus().isForbidden();
        client.get().uri("/customers/me").exchange().expectStatus().isUnauthorized();
    }

    @Test
    void chatbotRequiresBusinessRoleAndForwardsOriginalJwt() {
        client.get().uri("/chat?message=hello").exchange().expectStatus().isUnauthorized();
        client.get().uri("/chat?message=hello").headers(headers -> headers.setBearerAuth("unknown-token"))
                .exchange().expectStatus().isForbidden();
        client.get().uri("/chat?message=hello").headers(headers -> headers.setBearerAuth("client-token"))
                .exchange().expectStatus().isOk().expectHeader().valueEquals("X-Test-Original-Authorization", "true");
    }

    @Test
    void chatbotAllowsGetPreflightOnly() {
        client.options().uri("/chat").header(HttpHeaders.ORIGIN, ANGULAR_ORIGIN)
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET").exchange().expectStatus().isOk();
        client.options().uri("/chat").header(HttpHeaders.ORIGIN, ANGULAR_ORIGIN)
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST").exchange().expectStatus().isForbidden();
    }

    @ParameterizedTest
    @ValueSource(strings = {"POST", "PUT", "DELETE"})
    void meCannotBeWrittenEvenByAdvisor(String method) {
        client.method(HttpMethod.valueOf(method)).uri("/customers/me")
                .headers(headers -> headers.setBearerAuth("advisor-token"))
                .exchange().expectStatus().isForbidden();
    }

    @Test
    void meAllowsOnlyReadPreflights() {
        client.options().uri("/customers/me").header(HttpHeaders.ORIGIN, ANGULAR_ORIGIN)
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                .exchange().expectStatus().isOk();
        client.options().uri("/customers/me").header(HttpHeaders.ORIGIN, ANGULAR_ORIGIN)
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "PUT")
                .exchange().expectStatus().isForbidden();
    }

    @ParameterizedTest
    @CsvSource({"GET,/chat/anything", "POST,/chat", "POST,/mcp", "GET,/mcp", "GET,/actuator/info",
            "GET,/actuator/health/liveness", "GET,/customers/1/extra", "GET,/accounts/1/details/extra",
            "POST,/accounts/1", "PUT,/accounts/customer/1", "DELETE,/customers",
            "PATCH,/customers/1", "OPTIONS,/customers", "GET,/credit", "GET,/analytics"})
    void evenAdvisorCannotUseUndeclaredRoutes(String method, String path) {
        client.method(HttpMethod.valueOf(method)).uri(path)
                .headers(headers -> headers.setBearerAuth("advisor-token"))
                .exchange().expectStatus().isForbidden();
    }

    @Test
    void clientCannotEscalateUsingIdentityHeaders() {
        client.get().uri("/accounts").headers(headers -> headers.setBearerAuth("client-token"))
                .header("X-Roles", "ADVISOR").header("X-User-Id", "advisor")
                .exchange().expectStatus().isForbidden();
    }

    @Test
    void forwardingKeepsBearerAndRemovesSpoofedIdentity() {
        client.get().uri("/customers/1").headers(headers -> headers.setBearerAuth("client-token"))
                .header("X-User-Id", "another-user").header("X-Roles", "ADVISOR")
                .header("X-Forwarded-User", "another-user")
                .exchange().expectStatus().isOk()
                .expectHeader().valueEquals("X-Test-Original-Authorization", "true")
                .expectHeader().valueEquals("X-Test-Spoofed-Identity", "false");
    }

    @Test
    void authenticationDoesNotCreateSession() {
        client.get().uri("/customers/1").headers(headers -> headers.setBearerAuth("client-token"))
                .exchange().expectStatus().isOk().expectHeader().doesNotExist(HttpHeaders.SET_COOKIE);
        client.get().uri("/customers/1").exchange().expectStatus().isUnauthorized()
                .expectHeader().doesNotExist(HttpHeaders.SET_COOKIE);
    }

    @Test
    void basicAuthenticationIsNotAccepted() {
        client.get().uri("/customers/1").headers(headers -> headers.setBasicAuth("client", "test-password"))
                .exchange().expectStatus().isUnauthorized();
    }

    @Test
    void allowedAngularOriginGetsCorsHeader() {
        client.get().uri("/customers/1").headers(headers -> headers.setBearerAuth("client-token"))
                .header(HttpHeaders.ORIGIN, ANGULAR_ORIGIN).exchange().expectStatus().isOk()
                .expectHeader().valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, ANGULAR_ORIGIN);
    }

    @Test
    void legitimatePreflightDoesNotRequireToken() {
        client.options().uri("/accounts/1")
                .header(HttpHeaders.ORIGIN, ANGULAR_ORIGIN)
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "PUT")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "authorization, content-type")
                .exchange().expectStatus().isOk()
                .expectHeader().valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, ANGULAR_ORIGIN)
                .expectHeader().valueMatches(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS, ".*PUT.*");
    }

    @Test
    void foreignOriginIsRejected() {
        client.options().uri("/accounts/1")
                .header(HttpHeaders.ORIGIN, "http://other.example")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                .exchange().expectStatus().isForbidden()
                .expectHeader().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN);
    }

    @Test
    void undeclaredPreflightIsRejected() {
        client.options().uri("/mcp").header(HttpHeaders.ORIGIN, ANGULAR_ORIGIN)
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                .exchange().expectStatus().isForbidden();
    }

    @Test
    void preflightWithUnsupportedMethodIsRejected() {
        client.options().uri("/customers/1").header(HttpHeaders.ORIGIN, ANGULAR_ORIGIN)
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "PATCH")
                .exchange().expectStatus().isForbidden();
    }

    @ParameterizedTest
    @CsvSource({"GET,/accounts/1/operations,advisor-token",
            "GET,/analytics/accounts/1,advisor-token"})
    void advisorLedgerRoutes(String method, String path, String token) {
        client.method(HttpMethod.valueOf(method)).uri(path).exchange().expectStatus().isUnauthorized();
        client.method(HttpMethod.valueOf(method)).uri(path).headers(headers -> headers.setBearerAuth("client-token"))
                .exchange().expectStatus().isForbidden();
        client.method(HttpMethod.valueOf(method)).uri(path).headers(headers -> headers.setBearerAuth(token))
                .exchange().expectStatus().isOk();
    }

    @ParameterizedTest
    @CsvSource({"client-token", "advisor-token"})
    void depositAuthorizedRolesReachUpstream(String token) {
        client.post().uri("/accounts/1/operations")
                .headers(headers -> headers.setBearerAuth(token))
                .exchange().expectStatus().isOk()
                .expectBody(String.class).isEqualTo("upstream");
    }

    @Test
    void depositRequiresAuthentication() {
        client.post().uri("/accounts/1/operations")
                .exchange().expectStatus().isUnauthorized();

        client.post().uri("/accounts/1/operations")
                .headers(headers -> headers.setBearerAuth("invalid-token"))
                .exchange().expectStatus().isUnauthorized();
    }

    @Test
    void depositRejectsUnknownRole() {
        client.post().uri("/accounts/1/operations")
                .headers(headers -> headers.setBearerAuth("unknown-token"))
                .exchange().expectStatus().isForbidden();
    }

    @ParameterizedTest
    @CsvSource({"POST,/credits,client-token", "GET,/credits/me,client-token", "GET,/credits/CR-TEST,client-token",
            "GET,/credits/CR-TEST,advisor-token", "GET,/credits,advisor-token",
            "PATCH,/credits/CR-TEST/accept,advisor-token", "PATCH,/credits/CR-TEST/refuse,advisor-token"})
    void creditAuthorizedRoutesReachUpstream(String method, String path, String token) {
        client.method(HttpMethod.valueOf(method)).uri(path).headers(headers -> headers.setBearerAuth(token))
                .exchange().expectStatus().isOk().expectBody(String.class).isEqualTo("upstream");
    }

    @ParameterizedTest
    @CsvSource({"GET,/credits,client-token", "PATCH,/credits/CR-TEST/accept,client-token",
            "PATCH,/credits/CR-TEST/refuse,client-token", "POST,/credits,advisor-token", "GET,/credits/me,advisor-token",
            "GET,/credits/CR-TEST,unknown-token", "PUT,/credits/CR-TEST,advisor-token", "DELETE,/credits/CR-TEST,advisor-token",
            "POST,/credits/CR-TEST,advisor-token", "PATCH,/credits/CR-TEST,advisor-token", "GET,/credits/CR-TEST/extra,advisor-token",
            "GET,/credits/CR-TEST/accept,advisor-token", "PATCH,/credits/me,advisor-token"})
    void creditUnauthorizedRolesAndUndeclaredRoutesAreForbidden(String method, String path, String token) {
        client.method(HttpMethod.valueOf(method)).uri(path).headers(headers -> headers.setBearerAuth(token))
                .exchange().expectStatus().isForbidden();
    }

    @ParameterizedTest
    @CsvSource({"POST,/credits", "GET,/credits/me", "GET,/credits/CR-TEST", "GET,/credits",
            "PATCH,/credits/CR-TEST/accept", "PATCH,/credits/CR-TEST/refuse"})
    void creditRoutesRequireAuthentication(String method, String path) {
        client.method(HttpMethod.valueOf(method)).uri(path).exchange().expectStatus().isUnauthorized();
        client.method(HttpMethod.valueOf(method)).uri(path).headers(headers -> headers.setBearerAuth("invalid-token"))
                .exchange().expectStatus().isUnauthorized();
    }

    @Test
    void creditForwardingPreservesBearerAndStripsUntrustedHeaders() {
        client.get().uri("/credits/me").headers(headers -> headers.setBearerAuth("client-token"))
                .header("X-Customer-Id", "999").header("X-Advisor-Subject", "fake-advisor")
                .header("X-Submission-Channel", "TELEGRAM").header("X-Channel", "TELEGRAM").header("X-Roles", "ADVISOR")
                .exchange().expectStatus().isOk().expectHeader().valueEquals("X-Test-Original-Authorization", "true")
                .expectHeader().valueEquals("X-Test-Spoofed-Identity", "false");
    }

    @ParameterizedTest
    @CsvSource({"POST,/credits", "GET,/credits/me", "GET,/credits/CR-TEST", "GET,/credits",
            "PATCH,/credits/CR-TEST/accept", "PATCH,/credits/CR-TEST/refuse"})
    void creditPreflightAllowsDeclaredMethodForAngular(String method, String path) {
        client.options().uri(path).header(HttpHeaders.ORIGIN, ANGULAR_ORIGIN)
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, method)
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "authorization, content-type")
                .exchange().expectStatus().isOk().expectHeader().valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, ANGULAR_ORIGIN)
                .expectHeader().valueMatches(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS, ".*" + method + ".*");
    }

    @ParameterizedTest
    @CsvSource({"PATCH,/credits/me", "PATCH,/credits/CR-TEST", "DELETE,/credits/CR-TEST", "GET,/credits/CR-TEST/accept", "PATCH,/credits/CR-TEST/extra"})
    void creditPreflightRejectsUndeclaredMethodsAndRoutes(String method, String path) {
        client.options().uri(path).header(HttpHeaders.ORIGIN, ANGULAR_ORIGIN)
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, method).exchange().expectStatus().isForbidden();
    }

    @Test
    void creditPatchPreflightRejectsForeignOriginAndDoesNotAllowIdentityHeaders() {
        client.options().uri("/credits/CR-TEST/accept").header(HttpHeaders.ORIGIN, "http://other.example")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "PATCH").exchange().expectStatus().isForbidden();
        client.options().uri("/credits/CR-TEST/accept").header(HttpHeaders.ORIGIN, ANGULAR_ORIGIN)
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "PATCH")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "authorization,x-advisor-subject").exchange().expectStatus().isOk()
                .expectHeader().valueMatches(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS, "(?i)^authorization$");
        client.options().uri("/credits/CR-TEST/accept").header(HttpHeaders.ORIGIN, ANGULAR_ORIGIN)
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "PATCH")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "x-advisor-subject").exchange().expectStatus().isForbidden();
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class SimulatedJwtConfiguration {

        @Bean
        ReactiveJwtDecoder simulatedJwtDecoder() {
            return token -> {
                String role = switch (token) {
                    case "client-token" -> "CLIENT";
                    case "advisor-token" -> "ADVISOR";
                    case "unknown-token" -> "UNKNOWN";
                    default -> null;
                };
                if (role == null) {
                    return Mono.error(new BadJwtException("Invalid simulated token"));
                }
                Instant now = Instant.now();
                return Mono.just(Jwt.withTokenValue(token).header("alg", "RS256")
                        .subject("test-subject").issuedAt(now).expiresAt(now.plusSeconds(300))
                        .claim("realm_access", Map.of("roles", List.of(role))).build());
            };
        }
    }
}
