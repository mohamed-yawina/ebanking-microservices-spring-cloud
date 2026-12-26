package ma.emsi.creditservice;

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
import ma.emsi.creditservice.clients.CustomerRestClient;
import ma.emsi.creditservice.dto.CreditRequestCreateDTO;
import ma.emsi.creditservice.dto.CreditRequestResponseDTO;
import ma.emsi.creditservice.enums.SubmissionChannel;
import ma.emsi.creditservice.repositories.CreditRequestRepository;
import ma.emsi.creditservice.services.CreditCustomerContext;
import ma.emsi.creditservice.services.CreditRequestService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.cloud.openfeign.FeignClientBuilder;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Real RSA signatures and Boot decoder; Customer HTTP/JWKS are isolated test fixtures. */
@EnabledIfEnvironmentVariable(named = "CREDIT_TEST_DB_URL", matches = ".+")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = {
        "spring.config.location=optional:classpath:/credit-service-test.properties",
        "spring.cloud.config.enabled=false", "spring.cloud.config.import-check.enabled=false",
        "spring.cloud.discovery.enabled=false", "eureka.client.enabled=false",
        "spring.cloud.service-registry.auto-registration.enabled=false",
        "TELEGRAM_SERVICE_SUB=service-test",
        "TELEGRAM_PROOF_KEY=0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
        "spring.datasource.hikari.schema=credit_security_test",
        "spring.flyway.schemas=credit_security_test", "spring.flyway.default-schema=credit_security_test",
        "spring.jpa.properties.hibernate.default_schema=credit_security_test"
})
@TestPropertySource(locations = "file:../ebanking-config-repo/credit-service.properties")
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
class CreditRealJwtTest {
    private static final String ISSUER = "http://localhost:8180/realms/ebanking-realm";
    private static final String AUDIENCE = "ebanking-api";
    private static final String KEY_ID = "credit-test-key";
    private static final RSAKey SIGNING_KEY = key();
    private static final RSAKey OTHER_KEY = key();
    private static final CustomerFixture CUSTOMER = new CustomerFixture();
    private static final CreditRequestCreateDTO INPUT = new CreditRequestCreateDTO(new BigDecimal("125.25"), 12);

    @Autowired MockMvc mvc;
    @Autowired CreditRequestService service;
    @Autowired CreditRequestRepository repository;
    @Autowired CustomerRestClient customerClient;
    @Autowired ApplicationContext applicationContext;
    private CreditRequestResponseDTO first;
    private CreditRequestResponseDTO second;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        String url = System.getenv("CREDIT_TEST_DB_URL");
        if (url == null || !url.endsWith("/credit_test")) throw new IllegalStateException("Isolated database required");
        registry.add("spring.datasource.url", () -> url);
        registry.add("spring.datasource.username", () -> System.getenv("CREDIT_TEST_DB_USERNAME"));
        registry.add("spring.datasource.password", () -> System.getenv("CREDIT_TEST_DB_PASSWORD"));
        registry.add("KEYCLOAK_ISSUER_URI", () -> ISSUER);
        registry.add("KEYCLOAK_JWK_SET_URI", () -> CUSTOMER.url() + "/certs");
        registry.add("spring.cloud.openfeign.client.config.customer-service.url", CUSTOMER::url);
    }

    @Autowired org.springframework.jdbc.core.JdbcTemplate db;
    private static final String INTERNAL = "/internal/telegram/credit";
    private static final String LINK = "/credits/me/telegram";
    private static final String ROLE = "TELEGRAM_CREDIT_DELEGATE";
    private static final String AZP = "ebanking-telegram-service";
    private static final String AUD = "ebanking-credit-delegation";

    private static JWTClaimsSet.Builder delegate() {
        return claims("service-test", List.of(ROLE)).claim("azp", AZP).audience(AUD).jwtID("binding-test");
    }

    private String issue(String owner) throws Exception {
        String json = mvc.perform(post(LINK).header("Authorization", bearer(owner)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return new tools.jackson.databind.json.JsonMapper().readTree(json).get("code").asText();
    }

    private String event(String jwt, long sender, int number, String text, int status) throws Exception {
        String raw = Instant.now().getEpochSecond() + ":" + sender + ":" + number + ":" + text;
        String data = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        var mac = javax.crypto.Mac.getInstance("HmacSHA256");
        mac.init(new javax.crypto.spec.SecretKeySpec(java.util.HexFormat.of().parseHex("0123456789abcdef".repeat(4)), "HmacSHA256"));
        String proof = data + "." + java.util.HexFormat.of().formatHex(mac.doFinal(("binding-test." + data).getBytes()));
        return mvc.perform(post(INTERNAL).header("Authorization", bearer(jwt)).header("X-Telegram-Proof", proof))
                .andExpect(status().is(status)).andReturn().getResponse().getContentAsString();
    }

    @Test
    void onlyDedicatedServiceCanDelegate() throws Exception {
        for (var invalid : List.of(delegate().subject("client-one"), delegate().claim("azp", "other"),
                delegate().audience(AUDIENCE), delegate().claim("realm_access", Map.of("roles", List.of("CLIENT"))),
                delegate().claim("realm_access", Map.of("roles", List.of(ROLE, "ADVISOR"))))) {
            event(sign(invalid), 42, 1, "/credit", 401);
        }
        mvc.perform(post(INTERNAL).header("Authorization", bearer(sign(delegate())))
                .header("X-Telegram-Proof", "forged").header("X-Customer-Id", "1")).andExpect(status().isForbidden());
        mvc.perform(post("/credits").header("Authorization", bearer(sign(delegate())))).andExpect(status().isUnauthorized());
        mvc.perform(post(LINK).header("Authorization", bearer(sign(claims("advisor", List.of("ADVISOR"))))))
                .andExpect(status().isForbidden());
    }

    @Test
    void codeExpiryPrivateDialogueReplayAndRevocation() throws Exception {
        String serviceToken = sign(delegate());
        String owner = sign(claims("client-one", List.of("CLIENT")));
        String other = sign(claims("client-two", List.of("CLIENT")));
        String expired = issue(owner);
        db.update("UPDATE telegram_links SET expires_at = now()-interval '1 minute'");
        event(serviceToken, 42, 1, "/lier " + expired, 403);
        String code = issue(owner);
        event(serviceToken, 42, 2, "/lier " + code, 200);
        event(serviceToken, 43, 3, "/lier " + code, 403);
        event(serviceToken, 43, 4, "/credit", 403);
        mvc.perform(delete(LINK).header("Authorization", bearer(other))).andExpect(status().isNoContent());
        event(serviceToken, 42, 3, "/credit", 200);
        event(serviceToken, 42, 4, "2500", 200);
        String recap = event(serviceToken, 42, 5, "12", 200);
        assertTrue(recap.contains("2500 MAD") && recap.contains("12 mois"));
        String confirm = recap.substring(recap.indexOf("/confirmer"));
        event(serviceToken, 42, 6, "/annuler", 200);
        event(serviceToken, 42, 7, confirm, 200);
        event(serviceToken, 42, 8, "/credit", 200);
        db.update("UPDATE telegram_links SET expires_at=now()-interval '1 minute'");
        assertTrue(event(serviceToken, 42, 9, "2500", 200).contains("expiré"));
        event(serviceToken, 42, 10, "/credit", 200);
        event(serviceToken, 42, 11, "3000", 200);
        String summary = event(serviceToken, 42, 12, "18", 200);
        event(serviceToken, 42, 13, confirm, 200);
        assertEquals(2, repository.count());
        String command = summary.substring(summary.indexOf("/confirmer"));
        event(serviceToken, 43, 14, command, 403);
        String reply = event(serviceToken, 42, 14, command, 200);
        event(serviceToken, 42, 14, command, 403);
        event(serviceToken, 42, 15, command, 200);
        assertEquals(3, repository.count());
        mvc.perform(get("/credits?channel=TELEGRAM").header("Authorization", bearer(sign(claims("advisor", List.of("ADVISOR"))))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].customerId").value(1))
                .andExpect(jsonPath("$.content[0].amount").value(3000))
                .andExpect(jsonPath("$.content[0].durationMonths").value(18))
                .andExpect(jsonPath("$.content[0].reference").value(reply.substring(reply.indexOf("CR-"))));
        mvc.perform(get("/credits/me").header("Authorization", bearer(other)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(delete(LINK).header("Authorization", bearer(owner))).andExpect(status().isNoContent());
        event(serviceToken, 42, 16, "/credit", 403);
    }

    @Test
    void telegramStatusIsReadOnlyAndRestrictedToLinkedCustomer() throws Exception {
        String token = sign(delegate());
        String owner = sign(claims("client-one", List.of("CLIENT")));
        String advisor = sign(claims("advisor", List.of("ADVISOR")));

        var telegram = service.create(
                new CreditCustomerContext(1L, SubmissionChannel.TELEGRAM),
                INPUT);

        mvc.perform(patch("/credits/{reference}/accept", telegram.reference())
                .header("Authorization", bearer(advisor)))
                .andExpect(status().isOk());

        long before = repository.count();

        event(token, 42, 1, "/statut", 403);
        event(token, 42, 2, "/lier " + issue(owner), 200);

        String list = event(token, 42, 3, "/statut", 200);

        assertTrue(list.contains(first.reference()));
        assertTrue(list.contains(telegram.reference()));
        assertTrue(list.contains("Angular"));
        assertTrue(list.contains("Telegram"));
        assertTrue(list.contains("EN ATTENTE"));
        assertTrue(list.contains("ACCEPTÉE"));
        assertFalse(list.contains(second.reference()));

        String own = event(token, 42, 4,
                "/statut " + telegram.reference(), 200);

        assertTrue(own.contains(telegram.reference()));
        assertTrue(own.contains("ACCEPTÉE"));

        String foreign = event(token, 42, 5,
                "/statut " + second.reference(), 200);

        String missing = event(token, 42, 6,
                "/statut CR-" + java.util.UUID.randomUUID(), 200);

        assertEquals("Demande introuvable ou non accessible.", foreign);
        assertEquals(foreign, missing);

        assertTrue(event(token, 42, 7,
                "/statut invalide", 200).contains("Format attendu"));

        event(token, 42, 7, "/statut", 403);
        event(token, 43, 8, "/statut", 403);

        mvc.perform(delete(LINK)
                .header("Authorization", bearer(owner)))
                .andExpect(status().isNoContent());

        event(token, 42, 9, "/statut", 403);

        assertEquals(before, repository.count());
    }

    @BeforeEach
    void setup() {
        db.update("DELETE FROM telegram_links");
        CUSTOMER.reset();
        repository.deleteAll();
        first = service.create(new CreditCustomerContext(1L, SubmissionChannel.ANGULAR), INPUT);
        second = service.create(new CreditCustomerContext(2L, SubmissionChannel.ANGULAR), INPUT);
    }

    @AfterAll
    static void close() { CUSTOMER.close(); }

    @Test
    void realValidClientTokenIsPropagatedAndForeignResourcesAreHidden() throws Exception {
        String token = sign(claims("client-one", List.of("CLIENT")));
        mvc.perform(get("/credits/{reference}", first.reference()).header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .header("X-Customer-Id", "2").header("X-Roles", "ADVISOR"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.customerId").value(1));
        assertTrue(CUSTOMER.seen.stream().allMatch(value -> value.equals(bearer(token))));
        assertEquals(1, CUSTOMER.calls.get());
        mvc.perform(get("/credits/{reference}", second.reference()).header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .header("X-Customer-Id", "2"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.detail").value("Credit request not found"))
                .andExpect(jsonPath("$.customerId").doesNotExist());
        mvc.perform(get("/credits/me").header(HttpHeaders.AUTHORIZATION, bearer(token)).param("customerId", "2"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].customerId").value(1));
        String other = sign(claims("client-two", List.of("CLIENT")));
        mvc.perform(get("/credits/{reference}", first.reference()).header(HttpHeaders.AUTHORIZATION, bearer(other)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/credits/me").header(HttpHeaders.AUTHORIZATION, bearer(other)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].customerId").value(2));
    }

    @Test
    void realCreationUsesOnlyAuthenticatedIdentityAndAngularChannel() throws Exception {
        String token = sign(claims("client-two", List.of("CLIENT")));
        mvc.perform(post("/credits").header(HttpHeaders.AUTHORIZATION, bearer(token)).header("X-User-Id", "1")
                        .header("X-Submission-Channel", "TELEGRAM").param("channel", "TELEGRAM")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"amount\":200,\"durationMonths\":6}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.customerId").value(2))
                .andExpect(jsonPath("$.channel").value("ANGULAR")).andExpect(jsonPath("$.status").value("PENDING"));
        long count = repository.count();
        for (String field : List.of("customerId", "channel", "status", "advisorSubject")) {
            mvc.perform(post("/credits").header(HttpHeaders.AUTHORIZATION, bearer(token))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"amount\":200,\"durationMonths\":6,\"" + field + "\":\"fake\"}"))
                    .andExpect(status().isBadRequest());
        }
        assertEquals(count, repository.count());
        assertFalse(CUSTOMER.forgedHeaderForwarded);
    }

    @Test
    void realAdvisorDecisionsAndListUseSubjectWithoutCustomerLookup() throws Exception {
        String token = sign(claims("advisor-real-sub", List.of("ADVISOR")));
        mvc.perform(get("/credits").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2));
        mvc.perform(get("/credits/{reference}", first.reference()).header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());
        mvc.perform(patch("/credits/{reference}/accept", first.reference()).header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .header("X-Advisor-Subject", "forged"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.advisorSubject").value("advisor-real-sub"))
                .andExpect(jsonPath("$.status").value("ACCEPTED"));
        mvc.perform(patch("/credits/{reference}/refuse", second.reference()).header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"decisionReason\":\"Fixture reason\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.advisorSubject").value("advisor-real-sub"))
                .andExpect(jsonPath("$.status").value("REFUSED"));
        mvc.perform(patch("/credits/{reference}/accept", first.reference()).header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isConflict());
        assertEquals(0, CUSTOMER.calls.get());
    }

    @Test
    void realTokensWithUnknownOrMalformedRealmRolesAreForbidden() throws Exception {
        for (Object roles : List.of(List.of("ADMIN"), List.of("CLIENT", 7), "ADVISOR")) {
            String token = sign(claims("unknown", List.of("CLIENT")).claim("realm_access", Map.of("roles", roles)));
            mvc.perform(get("/credits/{reference}", first.reference()).header(HttpHeaders.AUTHORIZATION, bearer(token)))
                    .andExpect(status().isForbidden());
        }
        String resourceRole = sign(claims("unknown", List.of()).claim("resource_access", Map.of("api", Map.of("roles", List.of("CLIENT")))));
        mvc.perform(get("/credits/me").header(HttpHeaders.AUTHORIZATION, bearer(resourceRole))).andExpect(status().isForbidden());
        assertEquals(0, CUSTOMER.calls.get());
    }

    @Test
    void realClientAndAdvisorCannotCrossRoleRoutes() throws Exception {
        String client = sign(claims("client-one", List.of("CLIENT")));
        String advisor = sign(claims("advisor-real-sub", List.of("ADVISOR")));
        mvc.perform(get("/credits").header(HttpHeaders.AUTHORIZATION, bearer(client))).andExpect(status().isForbidden());
        mvc.perform(patch("/credits/{reference}/accept", first.reference()).header(HttpHeaders.AUTHORIZATION, bearer(client))).andExpect(status().isForbidden());
        mvc.perform(post("/credits").header(HttpHeaders.AUTHORIZATION, bearer(advisor))).andExpect(status().isForbidden());
        mvc.perform(get("/credits/me").header(HttpHeaders.AUTHORIZATION, bearer(advisor))).andExpect(status().isForbidden());
        mvc.perform(get("/v3/api-docs").header(HttpHeaders.AUTHORIZATION, bearer(advisor))).andExpect(status().isForbidden());
        assertEquals(0, CUSTOMER.calls.get());
    }

    @Test
    void missingMalformedAndInvalidSignatureTokensFailBeforeCustomerLookup() throws Exception {
        mvc.perform(get("/credits/me").header("X-User-Id", "1").header("X-Roles", "CLIENT")).andExpect(status().isUnauthorized());
        unauthorized("malformed-token");
        unauthorized(sign(claims("client-one", List.of("CLIENT")), OTHER_KEY, JWSAlgorithm.RS256));
        unauthorized(sign(claims("client-one", List.of("CLIENT")), SIGNING_KEY, JWSAlgorithm.RS512));
    }

    @Test
    void issuerAndAudienceAreMandatoryAndExact() throws Exception {
        unauthorized(sign(claims("client-one", List.of("CLIENT")).issuer("http://keycloak:8080/realms/ebanking-realm")));
        unauthorized(sign(claims("client-one", List.of("CLIENT")).audience("different-api")));
        unauthorized(sign(claims("client-one", List.of("CLIENT")).claim("aud", null)));
    }

    @Test
    void timestampsAndSubjectAreMandatoryWithOptionalNbf() throws Exception {
        unauthorized(sign(claims("client-one", List.of("CLIENT")).expirationTime(Date.from(Instant.now().minusSeconds(180)))));
        unauthorized(sign(claims("client-one", List.of("CLIENT")).expirationTime(null)));
        unauthorized(sign(claims(null, List.of("CLIENT"))));
        unauthorized(sign(claims("   ", List.of("CLIENT"))));
        unauthorized(sign(claims("client-one", List.of("CLIENT")).notBeforeTime(Date.from(Instant.now().plusSeconds(180)))));
        String valid = sign(claims("client-one", List.of("CLIENT")).notBeforeTime(Date.from(Instant.now().minusSeconds(10)))
                .audience(List.of("account", AUDIENCE)));
        mvc.perform(get("/credits/me").header(HttpHeaders.AUTHORIZATION, bearer(valid))).andExpect(status().isOk());
    }

    @Test
    void customerOutageAndUnassociatedIdentityFailClosedWithoutLeakingErrors() throws Exception {
        String client = sign(claims("client-one", List.of("CLIENT")));
        long before = repository.count();
        CUSTOMER.mode.set("503");
        mvc.perform(get("/credits/me").header(HttpHeaders.AUTHORIZATION, bearer(client)))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.detail").value("Customer Service unavailable"))
                .andExpect(jsonPath("$.customerId").doesNotExist());
        mvc.perform(post("/credits").header(HttpHeaders.AUTHORIZATION, bearer(client)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":100,\"durationMonths\":6}"))
                .andExpect(status().isServiceUnavailable());
        assertEquals(before, repository.count());
        CUSTOMER.mode.set("malformed");
        mvc.perform(get("/credits/me").header(HttpHeaders.AUTHORIZATION, bearer(client))).andExpect(status().isServiceUnavailable());
        CUSTOMER.mode.set("disconnect");
        mvc.perform(get("/credits/me").header(HttpHeaders.AUTHORIZATION, bearer(client)))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.detail").value("Customer Service unavailable"));
        CUSTOMER.mode.set("redirect");
        mvc.perform(get("/credits/me").header(HttpHeaders.AUTHORIZATION, bearer(client))).andExpect(status().isServiceUnavailable());
        assertEquals(0, CUSTOMER.probeCalls.get());
        CUSTOMER.mode.set("normal");
        String unassociated = sign(claims("unassociated", List.of("CLIENT")));
        mvc.perform(get("/credits/me").header(HttpHeaders.AUTHORIZATION, bearer(unassociated))).andExpect(status().isForbidden());
        CUSTOMER.mode.set("401");
        mvc.perform(get("/credits/me").header(HttpHeaders.AUTHORIZATION, bearer(client)))
                .andExpect(status().isUnauthorized()).andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"));
    }

    @Test
    void concurrentRealIdentitiesRemainIsolated() throws Exception {
        String one = sign(claims("client-one", List.of("CLIENT")));
        String two = sign(claims("client-two", List.of("CLIENT")));
        var executor = Executors.newFixedThreadPool(2);
        try {
            var left = executor.submit(() -> mvc.perform(get("/credits/me").header(HttpHeaders.AUTHORIZATION, bearer(one)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].customerId").value(1)));
            var right = executor.submit(() -> mvc.perform(get("/credits/me").header(HttpHeaders.AUTHORIZATION, bearer(two)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].customerId").value(2)));
            left.get(15, TimeUnit.SECONDS);
            right.get(15, TimeUnit.SECONDS);
            assertTrue(CUSTOMER.seen.contains(bearer(one)) && CUSTOMER.seen.contains(bearer(two)));
            assertEquals(2, CUSTOMER.calls.get());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void feignRequiresAuthenticatedJwtAndInterceptorIsNotGlobal() throws Exception {
        SecurityContextHolder.clearContext();
        assertThrows(AuthenticationCredentialsNotFoundException.class, customerClient::getCurrentCustomer);
        try {
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("fake", "fake", List.of(new SimpleGrantedAuthority("ROLE_CLIENT"))));
            assertThrows(AuthenticationCredentialsNotFoundException.class, customerClient::getCurrentCustomer);
            String token = sign(claims("client-one", List.of("CLIENT")));
            Jwt jwt = Jwt.withTokenValue(token).header("alg", "RS256").subject("client-one").build();
            SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_CLIENT"))));
            ProbeClient probe = new FeignClientBuilder(applicationContext).forType(ProbeClient.class, "credit-probe")
                    .url(CUSTOMER.url()).build();
            probe.probe();
            assertEquals(1, CUSTOMER.probeCalls.get());
            assertFalse(CUSTOMER.probeBearerSeen);
            assertEquals(0, CUSTOMER.calls.get());
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    interface ProbeClient { @GetMapping("/probe") void probe(); }

    @Test
    void healthIsPublicWithoutDetails() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist()).andExpect(jsonPath("$.details").doesNotExist());
    }

    private void unauthorized(String token) throws Exception {
        mvc.perform(get("/credits/me").header(HttpHeaders.AUTHORIZATION, bearer(token))).andExpect(status().isUnauthorized());
        assertEquals(0, CUSTOMER.calls.get());
    }

    private static JWTClaimsSet.Builder claims(String subject, List<String> roles) {
        Instant now = Instant.now();
        return new JWTClaimsSet.Builder().issuer(ISSUER).subject(subject).audience(AUDIENCE)
                .issueTime(Date.from(now.minusSeconds(10))).expirationTime(Date.from(now.plusSeconds(300)))
                .claim("realm_access", Map.of("roles", roles));
    }

    private static String sign(JWTClaimsSet.Builder claims) throws JOSEException {
        return sign(claims, SIGNING_KEY, JWSAlgorithm.RS256);
    }

    private static String sign(JWTClaimsSet.Builder claims, RSAKey key, JWSAlgorithm algorithm) throws JOSEException {
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(algorithm).keyID(KEY_ID).type(JOSEObjectType.JWT).build(), claims.build());
        jwt.sign(new RSASSASigner(key));
        return jwt.serialize();
    }

    private static RSAKey key() {
        try { return new RSAKeyGenerator(2048).keyID(KEY_ID).generate(); }
        catch (JOSEException e) { throw new IllegalStateException("RSA fixture unavailable", e); }
    }

    private static String bearer(String token) { return "Bearer " + token; }

    private static final class CustomerFixture implements AutoCloseable {
        private final HttpServer server;
        private final AtomicInteger calls = new AtomicInteger();
        private final AtomicInteger probeCalls = new AtomicInteger();
        private final AtomicReference<String> mode = new AtomicReference<>("normal");
        private final ConcurrentLinkedQueue<String> seen = new ConcurrentLinkedQueue<>();
        private volatile boolean probeBearerSeen;
        private volatile boolean forgedHeaderForwarded;

        CustomerFixture() {
            try {
                server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
                server.createContext("/certs", exchange -> reply(exchange, 200, new JWKSet(SIGNING_KEY.toPublicJWK()).toString()));
                server.createContext("/probe", exchange -> {
                    probeCalls.incrementAndGet();
                    probeBearerSeen = exchange.getRequestHeaders().getFirst("Authorization") != null;
                    reply(exchange, 204, "");
                });
                server.createContext("/customers/me", exchange -> {
                    calls.incrementAndGet();
                    String authorization = exchange.getRequestHeaders().getFirst("Authorization");
                    if (authorization != null) seen.add(authorization);
                    forgedHeaderForwarded |= exchange.getRequestHeaders().containsKey("X-User-Id")
                            || exchange.getRequestHeaders().containsKey("X-Customer-Id")
                            || exchange.getRequestHeaders().containsKey("X-Roles")
                            || exchange.getRequestHeaders().containsKey("X-Submission-Channel");
                    switch (mode.get()) {
                        case "503" -> reply(exchange, 503, "{\"private\":\"fixture-private-upstream-error\"}");
                        case "401" -> reply(exchange, 401, "{\"private\":\"fixture-private-upstream-error\"}");
                        case "malformed" -> reply(exchange, 200, "{\"id\":0}");
                        case "disconnect" -> exchange.close();
                        case "redirect" -> {
                            exchange.getResponseHeaders().set("Location", url() + "/probe");
                            reply(exchange, 302, "{}");
                        }
                        default -> {
                            String subject = subject(authorization);
                            if ("client-one".equals(subject)) reply(exchange, 200, "{\"id\":1,\"name\":\"fixture one\"}");
                            else if ("client-two".equals(subject)) reply(exchange, 200, "{\"id\":2,\"name\":\"fixture two\"}");
                            else reply(exchange, 403, "{\"private\":\"fixture-private-upstream-error\"}");
                        }
                    }
                });
                server.start();
            } catch (IOException e) { throw new IllegalStateException("Customer fixture unavailable", e); }
        }

        private static String subject(String authorization) {
            try {
                if (authorization == null || !authorization.startsWith("Bearer ")) return null;
                return SignedJWT.parse(authorization.substring(7)).getJWTClaimsSet().getSubject();
            } catch (Exception e) { return null; }
        }

        private static void reply(com.sun.net.httpserver.HttpExchange exchange, int status, String body) throws IOException {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, status == 204 ? -1 : bytes.length);
            try (var output = exchange.getResponseBody()) { if (status != 204) output.write(bytes); }
        }

        String url() { return "http://127.0.0.1:" + server.getAddress().getPort(); }
        void reset() {
            calls.set(0); probeCalls.set(0); mode.set("normal"); seen.clear(); probeBearerSeen = false; forgedHeaderForwarded = false;
        }
        @Override public void close() { server.stop(0); seen.clear(); }
    }
}
