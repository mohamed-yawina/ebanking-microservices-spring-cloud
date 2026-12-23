package ma.emsi.ebankservice.security;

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
import com.sun.net.httpserver.HttpServer;
import ma.emsi.ebankservice.repositories.BankAccountRepository;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Real Boot/Nimbus decoder and RSA signatures, with local JWKS and Customer HTTP fixtures.
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:ebank-jwt-test")
class EbankJwtValidationTest extends EbankSecurityTestSupport {

    private static final String ISSUER = "http://localhost:8180/realms/ebanking-realm";
    private static final String AUDIENCE = "ebanking-api";
    private static final String KEY_ID = "ebank-test-key";
    private static final RSAKey SIGNING_KEY = generateKey();
    private static final RSAKey OTHER_KEY = generateKey();
    private static final HttpServer JWKS = startJwks();
    private static final CustomerHttpStub CUSTOMER = new CustomerHttpStub();

    @Autowired
    private BankAccountRepository repository;

    @DynamicPropertySource
    static void jwtProperties(DynamicPropertyRegistry registry) {
        registerCustomerStub(registry, CUSTOMER);
        registry.add("KEYCLOAK_ISSUER_URI", () -> ISSUER);
        registry.add("KEYCLOAK_JWK_SET_URI", () -> "http://127.0.0.1:" + JWKS.getAddress().getPort() + "/certs");
    }

    @BeforeEach
    void resetCustomer() {
        CUSTOMER.reset();
    }

    @AfterAll
    static void stopServers() {
        JWKS.stop(0);
        CUSTOMER.close();
    }

    @Test
    void acceptsValidTokenAndForwardsItUnchanged() throws Exception {
        String token = sign(validClaims());
        mvc.perform(get("/accounts/{id}/details", accountId(1L)).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.customerId").value(1))
                .andExpect(jsonPath("$.customer.id").value(1));
        assertThat(CUSTOMER.lastPath.get()).isEqualTo("/customers/me");
        assertThat(CUSTOMER.lastAuthorization.get().equals("Bearer " + token)).isTrue();
    }

    @Test
    void validTokenCannotAccessAnotherCustomersAccount() throws Exception {
        mvc.perform(get("/accounts/{id}", accountId(2L)).header(HttpHeaders.AUTHORIZATION, "Bearer " + sign(validClaims())))
                .andExpect(status().isForbidden());
    }

    @Test
    void acceptsValidNbfAndMultipleAudiences() throws Exception {
        JWTClaimsSet.Builder claims = validClaims().notBeforeTime(Date.from(Instant.now().minusSeconds(30)))
                .audience(List.of("account", AUDIENCE));
        mvc.perform(get("/accounts/{id}", accountId(1L)).header(HttpHeaders.AUTHORIZATION, "Bearer " + sign(claims)))
                .andExpect(status().isOk());
    }

    @Test
    void rejectsMalformedToken() throws Exception {
        expectUnauthorized("invalid-token");
    }

    @Test
    void rejectsWrongSignature() throws Exception {
        expectUnauthorized(sign(validClaims(), OTHER_KEY, JWSAlgorithm.RS256));
    }

    @Test
    void rejectsAnotherSigningAlgorithm() throws Exception {
        expectUnauthorized(sign(validClaims(), SIGNING_KEY, JWSAlgorithm.RS512));
    }

    @Test
    void rejectsWrongIssuer() throws Exception {
        expectUnauthorized(sign(validClaims().issuer("http://keycloak:8080/realms/ebanking-realm")));
    }

    @Test
    void rejectsWrongAudience() throws Exception {
        expectUnauthorized(sign(validClaims().audience("another-api")));
    }

    @Test
    void rejectsMissingAudience() throws Exception {
        expectUnauthorized(sign(validClaims().claim("aud", null)));
    }

    @Test
    void rejectsExpiredToken() throws Exception {
        expectUnauthorized(sign(validClaims().expirationTime(Date.from(Instant.now().minusSeconds(120)))));
    }

    @Test
    void rejectsMissingExpiry() throws Exception {
        expectUnauthorized(sign(validClaims().expirationTime(null)));
    }

    @Test
    void rejectsMissingSubject() throws Exception {
        expectUnauthorized(sign(validClaims().subject(null)));
    }

    @Test
    void rejectsBlankSubject() throws Exception {
        expectUnauthorized(sign(validClaims().subject("   ")));
    }

    @Test
    void rejectsFutureNbf() throws Exception {
        expectUnauthorized(sign(validClaims().notBeforeTime(Date.from(Instant.now().plusSeconds(180)))));
    }

    private void expectUnauthorized(String token) throws Exception {
        mvc.perform(get("/accounts/{id}", accountId(1L)).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());
        assertThat(CUSTOMER.customerCalls.get()).isZero();
    }

    private String accountId(long customerId) {
        return repository.findByCustomerId(customerId).get(0).getId();
    }

    private JWTClaimsSet.Builder validClaims() {
        Instant now = Instant.now();
        return new JWTClaimsSet.Builder().issuer(ISSUER).subject("test-owner-sub")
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

    private static HttpServer startJwks() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            byte[] body = new JWKSet(SIGNING_KEY.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
            server.createContext("/certs", exchange -> {
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                try (var output = exchange.getResponseBody()) {
                    output.write(body);
                }
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException("Could not start test JWKS endpoint", e);
        }
    }
}
