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
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:statement-reader-test")
class StatementReaderSecurityTest extends EbankSecurityTestSupport {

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
        registry.add("STATEMENT_SERVICE_SUB", () -> "statement-service-test-sub");
        registry.add("bank.relay.enabled", () -> false);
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

    private static final String URL =
            "/internal/statements/operations";

    private JWTClaimsSet.Builder validClaims() {
        Instant now = Instant.now();

        return new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .subject("statement-service-test-sub")
                .audience("ebanking-statement-reader")
                .jwtID(java.util.UUID.randomUUID().toString())
                .issueTime(Date.from(now.minusSeconds(10)))
                .expirationTime(Date.from(now.plusSeconds(300)))
                .claim("azp", "ebanking-statement-service")
                .claim("realm_access",
                        Map.of("roles", List.of("STATEMENT_READER")));
    }

    private String month() {
        return java.time.YearMonth.now(
                java.time.ZoneOffset.UTC).toString();
    }

    private void reject(JWTClaimsSet.Builder claims) throws Exception {
        mvc.perform(get(URL)
                .param("month", month())
                .header(HttpHeaders.AUTHORIZATION,
                        "Bearer " + sign(claims)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsAnonymousRequest() throws Exception {
        mvc.perform(get(URL).param("month", month()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void acceptsDedicatedReader() throws Exception {
        mvc.perform(get(URL)
                .param("month", month())
                .header(HttpHeaders.AUTHORIZATION,
                        "Bearer " + sign(validClaims())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void rejectsClient() throws Exception {
        reject(validClaims()
                .subject("client-sub")
                .audience("ebanking-api")
                .claim("realm_access",
                        Map.of("roles", List.of("CLIENT"))));
    }

    @Test
    void rejectsAdvisor() throws Exception {
        reject(validClaims()
                .subject("advisor-sub")
                .audience("ebanking-api")
                .claim("realm_access",
                        Map.of("roles", List.of("ADVISOR"))));
    }

    @Test
    void rejectsWrongAudience() throws Exception {
        reject(validClaims().audience("ebanking-api"));
    }

    @Test
    void rejectsAdditionalAudience() throws Exception {
        reject(validClaims().audience(
                List.of("ebanking-statement-reader", "ebanking-api")));
    }

    @Test
    void rejectsWrongSubject() throws Exception {
        reject(validClaims().subject("another-service"));
    }

    @Test
    void rejectsWrongAuthorizedParty() throws Exception {
        reject(validClaims().claim("azp", "another-client"));
    }

    @Test
    void rejectsAdditionalRole() throws Exception {
        reject(validClaims().claim("realm_access",
                Map.of("roles",
                        List.of("STATEMENT_READER", "ADVISOR"))));
    }

    @Test
    void rejectsMissingTokenId() throws Exception {
        reject(validClaims().jwtID(null));
    }

    @Test
    void rejectsExpiredToken() throws Exception {
        reject(validClaims().expirationTime(
                Date.from(Instant.now().minusSeconds(120))));
    }

    @Test
    void rejectsWrongIssuer() throws Exception {
        reject(validClaims().issuer("http://invalid-issuer"));
    }

    @Test
    void rejectsResourceAccessClaim() throws Exception {
        reject(validClaims().claim("resource_access", Map.of()));
    }

    @Test
    void rejectsWrongSignature() throws Exception {
        mvc.perform(get(URL)
                .param("month", month())
                .header(HttpHeaders.AUTHORIZATION,
                        "Bearer " + sign(validClaims(),
                                OTHER_KEY, JWSAlgorithm.RS256)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsWriteRequest() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request
                .MockMvcRequestBuilders.post(URL)
                .header(HttpHeaders.AUTHORIZATION,
                        "Bearer " + sign(validClaims())))
                .andExpect(status().isForbidden());
    }

    @Test
    void readerCannotAccessPublicBankingApi() throws Exception {
        mvc.perform(get("/accounts")
                .header(HttpHeaders.AUTHORIZATION,
                        "Bearer " + sign(validClaims())))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsInvalidMonth() throws Exception {
        mvc.perform(get(URL)
                .param("month", "2026-13")
                .header(HttpHeaders.AUTHORIZATION,
                        "Bearer " + sign(validClaims())))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsInvalidPagination() throws Exception {
        mvc.perform(get(URL)
                .param("month", month())
                .param("limit", "1001")
                .header(HttpHeaders.AUTHORIZATION,
                        "Bearer " + sign(validClaims())))
                .andExpect(status().isBadRequest());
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

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate db;

    @Autowired
    private ma.emsi.ebankservice.ledger.Ledger ledger;

    private ma.emsi.ebankservice.entities.BankAccount openAccount() {
        return ledger.open(
                ma.emsi.ebankservice.entities.BankAccount.builder()
                        .id(java.util.UUID.randomUUID().toString())
                        .customerId(1L)
                        .balance(new java.math.BigDecimal("1000"))
                        .createdAt(java.time.LocalDate.now())
                        .type(ma.emsi.ebankservice.enums.AccountType.CURRENT_ACCOUNT)
                        .build());
    }

    private void operation(String accountId,
            ma.emsi.ebankservice.ledger.Ledger.Direction direction,
            String amount) {

        ledger.post(accountId,
                new ma.emsi.ebankservice.ledger.Ledger.Request(
                        java.util.UUID.randomUUID(),
                        direction,
                        new java.math.BigDecimal(amount)));
    }

    private org.springframework.test.web.servlet.ResultActions
            readOperations(String period, long after, int limit)
            throws Exception {

        return mvc.perform(get(URL)
                .param("month", period)
                .param("after", Long.toString(after))
                .param("limit", Integer.toString(limit))
                .header(HttpHeaders.AUTHORIZATION,
                        "Bearer " + sign(validClaims())));
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void returnsExactAmountsAndBalances() throws Exception {
        var account = openAccount();

        operation(account.getId(),
                ma.emsi.ebankservice.ledger.Ledger.Direction.CREDIT, "500");

        operation(account.getId(),
                ma.emsi.ebankservice.ledger.Ledger.Direction.DEBIT, "200");

        readOperations(month(), 0, 500)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].accountId").value(account.getId()))
                .andExpect(jsonPath("$[0].customerId").value(1))
                .andExpect(jsonPath("$[0].direction").value("CREDIT"))
                .andExpect(jsonPath("$[0].amount").value(500))
                .andExpect(jsonPath("$[0].previousBalance").value(1000))
                .andExpect(jsonPath("$[0].resultingBalance").value(1500))
                .andExpect(jsonPath("$[1].direction").value("DEBIT"))
                .andExpect(jsonPath("$[1].amount").value(200))
                .andExpect(jsonPath("$[1].previousBalance").value(1500))
                .andExpect(jsonPath("$[1].resultingBalance").value(1300));
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void paginatesWithoutDuplicateOperations() throws Exception {
        var account = openAccount();

        operation(account.getId(),
                ma.emsi.ebankservice.ledger.Ledger.Direction.CREDIT, "500");

        operation(account.getId(),
                ma.emsi.ebankservice.ledger.Ledger.Direction.DEBIT, "200");

        long firstSequence = db.queryForObject(
                "select min(seq) from ledger where account = ?",
                Long.class, account.getId());

        readOperations(month(), 0, 1)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].ledgerSequence").value(firstSequence));

        readOperations(month(), firstSequence, 1)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].direction").value("DEBIT"));
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void excludesOperationsOutsideRequestedMonth() throws Exception {
        var account = openAccount();

        operation(account.getId(),
                ma.emsi.ebankservice.ledger.Ledger.Direction.CREDIT, "500");

        String previousMonth = java.time.YearMonth.now(
                java.time.ZoneOffset.UTC).minusMonths(1).toString();

        readOperations(previousMonth, 0, 500)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void preservesClosedAccountHistory() throws Exception {
        var account = openAccount();

        operation(account.getId(),
                ma.emsi.ebankservice.ledger.Ledger.Direction.CREDIT, "500");

        ledger.close(account.getId());

        readOperations(month(), 0, 500)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].accountId").value(account.getId()))
                .andExpect(jsonPath("$[0].customerId").value(1))
                .andExpect(jsonPath("$[0].resultingBalance").value(1500));
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void rejectsUnverifiedHistoricalOwnership() throws Exception {
        var account = openAccount();

        operation(account.getId(),
                ma.emsi.ebankservice.ledger.Ledger.Direction.CREDIT, "500");

        db.update("delete from account_ownership where account_id = ?",
                account.getId());

        readOperations(month(), 0, 500)
                .andExpect(status().isConflict());
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void preservesDecimalPrecision() throws Exception {
        var account = openAccount();

        operation(account.getId(),
                ma.emsi.ebankservice.ledger.Ledger.Direction.CREDIT, "0.10");

        operation(account.getId(),
                ma.emsi.ebankservice.ledger.Ledger.Direction.CREDIT, "0.20");

        readOperations(month(), 0, 500)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[1].resultingBalance").value(1000.30));

        var balance = db.queryForObject(
                "select resulting_balance from ledger where account = ? order by seq desc limit 1",
                java.math.BigDecimal.class, account.getId());

        assertThat(balance).isEqualByComparingTo("1000.30");
    }
}
