package ma.emsi.gatewayservice.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import reactor.core.publisher.Mono;
import reactor.netty.DisposableServer;
import reactor.netty.http.server.HttpServer;

import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;

// Real Nimbus decoder, real RSA signatures and a local HTTP JWKS endpoint.
class GatewayJwtValidationTest extends GatewaySecurityTestSupport {

    private static final String ISSUER = "http://localhost:8180/realms/ebanking-realm";
    private static final String AUDIENCE = "ebanking-api";
    private static final String KEY_ID = "gateway-test-key";
    private static final RSAKey SIGNING_KEY = generateKey();
    private static final RSAKey OTHER_KEY = generateKey();
    private static final DisposableServer UPSTREAM = startUpstream();
    private static final DisposableServer JWKS = HttpServer.create().host("127.0.0.1").port(0)
            .handle((request, response) -> response.header("Content-Type", "application/json")
                    .sendString(Mono.just(new JWKSet(SIGNING_KEY.toPublicJWK()).toString())))
            .bindNow();

    @DynamicPropertySource
    static void jwtProperties(DynamicPropertyRegistry registry) {
        registerUpstream(registry, UPSTREAM);
        registry.add("KEYCLOAK_ISSUER_URI", () -> ISSUER);
        registry.add("KEYCLOAK_JWK_SET_URI", () -> "http://127.0.0.1:" + JWKS.port() + "/certs");
    }

    @AfterAll
    static void stopServers() {
        UPSTREAM.disposeNow();
        JWKS.disposeNow();
    }

    @Test
    void acceptsValidSignatureAndClaimsWithoutNbf() throws JOSEException {
        String token = sign(validClaims());
        client.get().uri("/customers/1").headers(headers -> headers.setBearerAuth(token))
                .exchange().expectStatus().isOk().expectBody(String.class).isEqualTo("upstream");
    }

    @Test
    void acceptsValidNbfAndMultipleAudiences() throws JOSEException {
        JWTClaimsSet.Builder claims = validClaims().notBeforeTime(Date.from(Instant.now().minusSeconds(30)))
                .audience(List.of("account", AUDIENCE));
        String token = sign(claims);
        client.get().uri("/customers/1").headers(headers -> headers.setBearerAuth(token))
                .exchange().expectStatus().isOk();
    }

    @Test
    void telegramAssociationIsLimitedToTheClientAndInternalDelegationStaysPrivate() throws JOSEException {
        String clientJwt = sign(validClaims());
        String advisor = sign(validClaims().claim("realm_access", Map.of("roles", List.of("ADVISOR"))));
        for (var method : List.of(org.springframework.http.HttpMethod.POST, org.springframework.http.HttpMethod.DELETE)) {
            client.method(method).uri("/credits/me/telegram").headers(h -> h.setBearerAuth(clientJwt))
                    .exchange().expectStatus().isOk();
            client.method(method).uri("/credits/me/telegram").headers(h -> h.setBearerAuth(advisor))
                    .exchange().expectStatus().isForbidden();
        }
        client.post().uri("/internal/telegram/credit").headers(h -> h.setBearerAuth(clientJwt))
                .exchange().expectStatus().isForbidden();
    }

    @Test
    void creditRouteUsesTheSameRealIssuerAndAudienceValidation() throws JOSEException {
        String valid = sign(validClaims());
        client.get().uri("/credits/me").headers(headers -> headers.setBearerAuth(valid))
                .exchange().expectStatus().isOk();
        String wrongAudience = sign(validClaims().audience("another-api"));
        client.get().uri("/credits/me").headers(headers -> headers.setBearerAuth(wrongAudience))
                .exchange().expectStatus().isUnauthorized();
        String wrongIssuer = sign(validClaims().issuer("http://keycloak:8080/realms/ebanking-realm"));
        client.get().uri("/credits/me").headers(headers -> headers.setBearerAuth(wrongIssuer))
                .exchange().expectStatus().isUnauthorized();
    }

    @Test
    void rejectsIncorrectSignatureWithKnownKeyId() throws JOSEException {
        expectUnauthorized(sign(validClaims(), OTHER_KEY, JWSAlgorithm.RS256));
    }

    @Test
    void rejectsOtherSigningAlgorithm() throws JOSEException {
        expectUnauthorized(sign(validClaims(), SIGNING_KEY, JWSAlgorithm.RS512));
    }

    @Test
    void rejectsIncorrectIssuer() throws JOSEException {
        expectUnauthorized(sign(validClaims().issuer("http://keycloak:8080/realms/ebanking-realm")));
    }

    @Test
    void rejectsIncorrectAudience() throws JOSEException {
        expectUnauthorized(sign(validClaims().audience("another-api")));
    }

    @Test
    void rejectsMissingAudience() throws JOSEException {
        expectUnauthorized(sign(validClaims().claim("aud", null)));
    }

    @Test
    void rejectsExpiredToken() throws JOSEException {
        expectUnauthorized(sign(validClaims().expirationTime(Date.from(Instant.now().minusSeconds(120)))));
    }

    @Test
    void rejectsMissingExpiry() throws JOSEException {
        expectUnauthorized(sign(validClaims().expirationTime(null)));
    }

    @Test
    void rejectsMissingSubject() throws JOSEException {
        expectUnauthorized(sign(validClaims().subject(null)));
    }

    @Test
    void rejectsBlankSubject() throws JOSEException {
        expectUnauthorized(sign(validClaims().subject("   ")));
    }

    @Test
    void rejectsFutureNbf() throws JOSEException {
        expectUnauthorized(sign(validClaims().notBeforeTime(Date.from(Instant.now().plusSeconds(180)))));
    }

    private void expectUnauthorized(String token) {
        client.get().uri("/customers/1").headers(headers -> headers.setBearerAuth(token))
                .exchange().expectStatus().isUnauthorized();
    }

    private JWTClaimsSet.Builder validClaims() {
        Instant now = Instant.now();
        return new JWTClaimsSet.Builder().issuer(ISSUER).subject("test-subject")
                .audience(AUDIENCE).issueTime(Date.from(now.minusSeconds(300)))
                .expirationTime(Date.from(now.plusSeconds(300)))
                .claim("realm_access", Map.of("roles", List.of("CLIENT")));
    }

    private String sign(JWTClaimsSet.Builder claims) throws JOSEException {
        return sign(claims, SIGNING_KEY, JWSAlgorithm.RS256);
    }

    private String sign(JWTClaimsSet.Builder claims, RSAKey key, JWSAlgorithm algorithm) throws JOSEException {
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(algorithm).keyID(KEY_ID)
                .type(JOSEObjectType.JWT).build(), claims.build());
        jwt.sign(new RSASSASigner(key));
        return jwt.serialize();
    }

    private static RSAKey generateKey() {
        try {
            return new RSAKeyGenerator(2048).keyID(KEY_ID).generate();
        } catch (JOSEException e) {
            throw new IllegalStateException("Could not generate test RSA key", e);
        }
    }
}
