package ma.emsi.ebankservice.security;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import ma.emsi.ebankservice.clients.CustomerRestClient;
import ma.emsi.ebankservice.repositories.BankAccountRepository;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.cloud.openfeign.FeignClientBuilder;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Synthetic JWTs, real MVC filters, real JPA/H2 and real Feign HTTP transport.
@Import(EbankAuthorizationTest.SimulatedJwtConfiguration.class)
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:ebank-authorization-test")
@Transactional
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class EbankAuthorizationTest extends EbankSecurityTestSupport {

    private static final CustomerHttpStub CUSTOMER = new CustomerHttpStub();

    @Autowired
    private BankAccountRepository repository;
    @Autowired
    private CustomerRestClient customerRestClient;
    @Autowired
    private CircuitBreakerRegistry circuitBreakerRegistry;
    @Autowired
    private ApplicationContext context;

    @DynamicPropertySource
    static void customerProperties(DynamicPropertyRegistry registry) {
        registerCustomerStub(registry, CUSTOMER);
    }

    @BeforeAll
    void startupDoesNotCallCustomer() {
        assertThat(repository.count()).isEqualTo(15);
        assertThat(CUSTOMER.customerCalls.get()).isZero();
    }

    @BeforeEach
    void resetCustomer() {
        CUSTOMER.reset();
        circuitBreakerRegistry.circuitBreaker("customerService").reset();
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @AfterAll
    static void stopCustomer() {
        CUSTOMER.close();
    }

    @Test
    void seedAndHealthRemainAvailableWithoutJwtOrCustomerCall() throws Exception {
        assertThat(repository.findByCustomerId(1L)).hasSize(5);
        assertThat(repository.findByCustomerId(2L)).hasSize(5);
        assertThat(repository.findByCustomerId(3L)).hasSize(5);
        mvc.perform(get("/actuator/health")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist())
                .andExpect(jsonPath("$.details").doesNotExist());
        assertThat(CUSTOMER.customerCalls.get()).isZero();
    }

    @Test
    void missingAndInvalidTokenReturn401BeforeFeign() throws Exception {
        mvc.perform(get("/accounts/{id}", accountId(1L))).andExpect(status().isUnauthorized());
        mvc.perform(get("/accounts/{id}", accountId(1L)).header(HttpHeaders.AUTHORIZATION, "Bearer invalid-token"))
                .andExpect(status().isUnauthorized());
        assertThat(CUSTOMER.customerCalls.get()).isZero();
    }

    @Test
    void clientReadsOwnAccountAndOriginalJwtReachesMe() throws Exception {
        String id = accountId(1L);
        mvc.perform(get("/accounts/{id}", id).header(HttpHeaders.AUTHORIZATION, "Bearer owner-token")
                        .header("X-User-Id", "2").header("X-Roles", "ADVISOR"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.customerId").value(1));
        assertThat(CUSTOMER.lastPath.get()).isEqualTo("/customers/me");
        assertThat(CUSTOMER.lastAuthorization.get()).isEqualTo("Bearer owner-token");
        assertThat(CUSTOMER.customerCalls.get()).isEqualTo(1);
    }

    @Test
    void detailsReuseVerifiedCurrentCustomerAndAccount() throws Exception {
        mvc.perform(get("/accounts/{id}/details", accountId(2L))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer other-token"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.customerId").value(2))
                .andExpect(jsonPath("$.customer.id").value(2))
                .andExpect(jsonPath("$.customer.name").value("Test Customer 2"));
        assertThat(CUSTOMER.lastPath.get()).isEqualTo("/customers/me");
        assertThat(CUSTOMER.lastAuthorization.get()).isEqualTo("Bearer other-token");
        assertThat(CUSTOMER.customerCalls.get()).isEqualTo(1);
    }

    @Test
    void clientCanListOnlyOwnAccounts() throws Exception {
        mvc.perform(get("/accounts/customer/1").header(HttpHeaders.AUTHORIZATION, "Bearer owner-token"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(5))
                .andExpect(jsonPath("$[0].customerId").value(1));
        mvc.perform(get("/accounts/customer/2").header(HttpHeaders.AUTHORIZATION, "Bearer owner-token")
                        .param("customerId", "1").param("sub", "other-sub").header("X-User-Id", "2"))
                .andExpect(status().isForbidden());
        assertThat(CUSTOMER.lastPath.get()).isEqualTo("/customers/me");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "/details"})
    void otherAccountAndMissingAccountAreIndistinguishable(String suffix) throws Exception {
        mvc.perform(get("/accounts/" + accountId(2L) + suffix).header(HttpHeaders.AUTHORIZATION, "Bearer owner-token"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/accounts/nonexistent-account" + suffix).header(HttpHeaders.AUTHORIZATION, "Bearer owner-token"))
                .andExpect(status().isForbidden());
    }

    @Test
    void unlinkedClientCannotReadAnyAccountOrList() throws Exception {
        mvc.perform(get("/accounts/{id}", accountId(1L)).header(HttpHeaders.AUTHORIZATION, "Bearer unlinked-token"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/accounts/{id}/details", accountId(1L)).header(HttpHeaders.AUTHORIZATION, "Bearer unlinked-token"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/accounts/customer/1").header(HttpHeaders.AUTHORIZATION, "Bearer unlinked-token"))
                .andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @CsvSource({"GET,/accounts", "POST,/accounts", "PUT,/accounts/some-id", "DELETE,/accounts/some-id"})
    void clientCannotListGloballyOrWrite(String method, String path) throws Exception {
        mvc.perform(request(HttpMethod.valueOf(method), path).header(HttpHeaders.AUTHORIZATION, "Bearer owner-token")
                        .header("X-Roles", "ADVISOR").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":2,\"balance\":9999}"))
                .andExpect(status().isForbidden());
        assertThat(CUSTOMER.customerCalls.get()).isZero();
    }

    @Test
    void advisorCanReadAllAccountsAndAnyCustomerWithoutMeCall() throws Exception {
        mvc.perform(get("/accounts").header(HttpHeaders.AUTHORIZATION, "Bearer advisor-token"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(15));
        mvc.perform(get("/accounts/{id}", accountId(2L)).header(HttpHeaders.AUTHORIZATION, "Bearer advisor-token"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.customerId").value(2));
        mvc.perform(get("/accounts/customer/3").header(HttpHeaders.AUTHORIZATION, "Bearer advisor-token"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(5));
        mvc.perform(get("/accounts/nonexistent-account").header(HttpHeaders.AUTHORIZATION, "Bearer advisor-token"))
                .andExpect(status().isNotFound());
        assertThat(CUSTOMER.customerCalls.get()).isZero();
    }

    @Test
    void advisorDetailsUseCustomerByIdAndPropagateJwt() throws Exception {
        mvc.perform(get("/accounts/{id}/details", accountId(2L)).header(HttpHeaders.AUTHORIZATION, "Bearer advisor-token"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.customer.id").value(2))
                .andExpect(jsonPath("$.balance").isNumber());
        assertThat(CUSTOMER.lastPath.get()).isEqualTo("/customers/2");
        assertThat(CUSTOMER.lastAuthorization.get()).isEqualTo("Bearer advisor-token");
        assertThat(CUSTOMER.customerCalls.get()).isEqualTo(1);
    }

    @Test
    void operationJournal() throws Exception {
        String url = "/accounts/" + accountId(1L) + "/operations";
        String request = """
                {"operationId":"edbe1488-b2d6-4247-97b7-178e62ff3425","direction":"DEBIT","amount":0.10}
                """;
        mvc.perform(get(url)).andExpect(status().isUnauthorized());
        mvc.perform(get(url).header("Authorization", "Bearer owner-token")).andExpect(status().isForbidden());
        mvc.perform(post(url).header("Authorization", "Bearer owner-token").contentType("application/json")
                .content(request)).andExpect(status().isForbidden());
        for (int i = 0; i < 2; i++) {
            mvc.perform(post(url).header("Authorization", "Bearer advisor-token").contentType("application/json")
                    .content(request)).andExpect(status().isOk());
        }
        mvc.perform(post(url).header("Authorization", "Bearer advisor-token").contentType("application/json")
                .content(request.replace("DEBIT", "CREDIT"))).andExpect(status().isConflict());
        mvc.perform(post(url).header("Authorization", "Bearer advisor-token").contentType("application/json")
                .content(request.replace("0.10", "0.001"))).andExpect(status().isBadRequest());
        mvc.perform(get(url).header("Authorization", "Bearer advisor-token"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void advisorCrudPreservesExistingBehavior() throws Exception {
        String id = accountId(3L);
        mvc.perform(post("/accounts").header(HttpHeaders.AUTHORIZATION, "Bearer advisor-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"injected-id\",\"balance\":500,\"customerId\":1,\"type\":\"CURRENT_ACCOUNT\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").isString())
                .andExpect(jsonPath("$.balance").value(500)).andExpect(jsonPath("$.createdAt").isString());
        assertThat(repository.existsById("injected-id")).isFalse();
        mvc.perform(put("/accounts/{id}", id).header(HttpHeaders.AUTHORIZATION, "Bearer advisor-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"balance\":750,\"customerId\":2,\"type\":\"SAVING_ACCOUNT\"}"))
                .andExpect(status().isConflict());

        mvc.perform(put("/accounts/{id}", id).header(HttpHeaders.AUTHORIZATION, "Bearer advisor-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"balance\":750,\"customerId\":3,\"type\":\"SAVING_ACCOUNT\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(750))
                .andExpect(jsonPath("$.customerId").value(3))
                .andExpect(jsonPath("$.type").value("SAVING_ACCOUNT"));
        mvc.perform(delete("/accounts/{id}", id).header(HttpHeaders.AUTHORIZATION, "Bearer advisor-token"))
                .andExpect(status().isNoContent());
        assertThat(repository.existsById(id)).isFalse();
        assertThat(CUSTOMER.customerCalls.get()).isZero();
    }

    @Test
    void customerOutageReturns503WithoutAccountDataForClientAndAdvisor() throws Exception {
        CUSTOMER.mode = CustomerHttpStub.Mode.UNAVAILABLE;
        for (String token : List.of("owner-token", "advisor-token")) {
            mvc.perform(get("/accounts/{id}/details", accountId(1L)).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(result -> assertThat(result.getResponse().getContentAsString()).doesNotContain("balance", "customerId"));
        }
        mvc.perform(get("/accounts/{id}", accountId(1L)).header(HttpHeaders.AUTHORIZATION, "Bearer owner-token"))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void networkFailureReturns503() throws Exception {
        CUSTOMER.mode = CustomerHttpStub.Mode.CONNECTION_FAILURE;
        mvc.perform(get("/accounts/customer/1").header(HttpHeaders.AUTHORIZATION, "Bearer owner-token"))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void invalidCustomerResponseDoesNotAuthorizeAccess() throws Exception {
        CUSTOMER.mode = CustomerHttpStub.Mode.INVALID_RESPONSE;
        mvc.perform(get("/accounts/{id}", accountId(1L)).header(HttpHeaders.AUTHORIZATION, "Bearer owner-token"))
                .andExpect(status().isBadGateway());
    }

    @Test
    void downstream401Remains401() throws Exception {
        CUSTOMER.mode = CustomerHttpStub.Mode.UNAUTHORIZED;
        mvc.perform(get("/accounts/{id}", accountId(1L)).header(HttpHeaders.AUTHORIZATION, "Bearer owner-token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void downstream403DoesNotTripCircuitBreakerOrExposeDetails() throws Exception {
        CUSTOMER.mode = CustomerHttpStub.Mode.FORBIDDEN;
        for (int i = 0; i < 4; i++) {
            mvc.perform(get("/accounts/{id}/details", accountId(1L)).header(HttpHeaders.AUTHORIZATION, "Bearer advisor-token"))
                    .andExpect(status().isForbidden());
        }
        CircuitBreaker breaker = circuitBreakerRegistry.circuitBreaker("customerService");
        assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.CLOSED);
        assertThat(breaker.getMetrics().getNumberOfFailedCalls()).isZero();
        CUSTOMER.mode = CustomerHttpStub.Mode.NORMAL;
        mvc.perform(get("/accounts/{id}/details", accountId(1L)).header(HttpHeaders.AUTHORIZATION, "Bearer advisor-token"))
                .andExpect(status().isOk());
    }

    @Test
    void openCircuitFailsClosedWithoutAnotherRemoteCall() throws Exception {
        CUSTOMER.mode = CustomerHttpStub.Mode.UNAVAILABLE;
        for (int i = 0; i < 3; i++) {
            mvc.perform(get("/accounts/{id}", accountId(1L)).header(HttpHeaders.AUTHORIZATION, "Bearer owner-token"))
                    .andExpect(status().isServiceUnavailable());
        }
        assertThat(circuitBreakerRegistry.circuitBreaker("customerService").getState()).isEqualTo(CircuitBreaker.State.OPEN);
        int calls = CUSTOMER.customerCalls.get();
        CUSTOMER.mode = CustomerHttpStub.Mode.NORMAL;
        mvc.perform(get("/accounts/{id}/details", accountId(1L)).header(HttpHeaders.AUTHORIZATION, "Bearer owner-token"))
                .andExpect(status().isServiceUnavailable());
        assertThat(CUSTOMER.customerCalls.get()).isEqualTo(calls);
    }

    @Test
    void feignRejectsCallsWithoutAuthenticatedUserJwt() {
        SecurityContextHolder.clearContext();
        assertThatThrownBy(customerRestClient::getCurrentCustomer).isInstanceOf(AuthenticationCredentialsNotFoundException.class);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated("test-user", "test-password", List.of()));
        assertThatThrownBy(customerRestClient::getCurrentCustomer).isInstanceOf(AuthenticationCredentialsNotFoundException.class);
        assertThat(CUSTOMER.customerCalls.get()).isZero();
    }

    @Test
    void unrelatedFeignClientDoesNotReceiveBearerToken() {
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(
                simulatedJwt("owner-token"), List.of(new SimpleGrantedAuthority("ROLE_CLIENT"))));
        ProbeClient probe = new FeignClientBuilder(context).forType(ProbeClient.class, "security-probe")
                .url(CUSTOMER.probeUrl()).build();
        assertThat(probe.probe()).isEqualTo("probe");
        assertThat(CUSTOMER.probeCalls.get()).isEqualTo(1);
        assertThat(CUSTOMER.probeAuthorization.get()).isNull();
    }

    @Test
    void customerRedirectCannotLeakBearerToOtherDestination() throws Exception {
        CUSTOMER.mode = CustomerHttpStub.Mode.REDIRECT;
        mvc.perform(get("/accounts/{id}", accountId(1L)).header(HttpHeaders.AUTHORIZATION, "Bearer owner-token"))
                .andExpect(status().isBadGateway());
        assertThat(CUSTOMER.probeCalls.get()).isZero();
    }

    @ParameterizedTest
    @CsvSource({"GET,/actuator/info", "GET,/h2-console", "GET,/v3/api-docs", "GET,/accounts/id/extra",
            "POST,/accounts/id", "PUT,/accounts/customer/1", "DELETE,/accounts", "PATCH,/accounts/id"})
    void undeclaredRoutesAreForbidden(String method, String path) throws Exception {
        mvc.perform(request(HttpMethod.valueOf(method), path).header(HttpHeaders.AUTHORIZATION, "Bearer advisor-token"))
                .andExpect(status().isForbidden());
    }

    @Test
    void unknownRolesAreForbidden() throws Exception {
        mvc.perform(get("/accounts/{id}", accountId(1L)).header(HttpHeaders.AUTHORIZATION, "Bearer unknown-token"))
                .andExpect(status().isForbidden());
        assertThat(CUSTOMER.customerCalls.get()).isZero();
    }

    @Test
    void clientDepositIsSecureAndIdempotent() throws Exception {
        String id = accountId(1L);
        String url = "/accounts/" + id + "/operations";
        var before = repository.findById(id).orElseThrow().getBalance();

        String body = """
                {"operationId":"8de14888-b2d6-4247-97b7-178e62ff3425","direction":"CREDIT","amount":100.00}
                """;

        for (int i = 0; i < 2; i++) {
            mvc.perform(post(url)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer owner-token")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.direction").value("CREDIT"));
        }

        mvc.perform(get(url)
                .header(HttpHeaders.AUTHORIZATION, "Bearer advisor-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].resultingBalance")
                        .value(before.add(new java.math.BigDecimal("100")).doubleValue()));
    }

    @Test
    void clientCannotDepositOnAnotherAccount() throws Exception {
        String body = """
                {"operationId":"8de14888-b2d6-4247-97b7-178e62ff3426","direction":"CREDIT","amount":100}
                """;

        mvc.perform(post("/accounts/{id}/operations", accountId(2L))
                .header(HttpHeaders.AUTHORIZATION, "Bearer owner-token")
                .header("X-Customer-Id", "2")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
                .andExpect(status().isForbidden());
    }

    @Test
    void clientCannotWithdrawMoney() throws Exception {
        mvc.perform(post("/accounts/{id}/operations", accountId(1L))
                .header(HttpHeaders.AUTHORIZATION, "Bearer owner-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"operationId":"8de14888-b2d6-4247-97b7-178e62ff3427","direction":"DEBIT","amount":100}
                    """))
                .andExpect(status().isForbidden());
    }

    @Test
    void clientCannotDepositNegativeAmount() throws Exception {
        mvc.perform(post("/accounts/{id}/operations", accountId(1L))
                .header(HttpHeaders.AUTHORIZATION, "Bearer owner-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"operationId":"8de14888-b2d6-4247-97b7-178e62ff3428","direction":"CREDIT","amount":-100}
                    """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unlinkedClientCannotDeposit() throws Exception {
        mvc.perform(post("/accounts/{id}/operations", accountId(1L))
                .header(HttpHeaders.AUTHORIZATION, "Bearer unlinked-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"operationId":"8de14888-b2d6-4247-97b7-178e62ff3429","direction":"CREDIT","amount":100}
                    """))
                .andExpect(status().isForbidden());
    }

    @Test
    void customerOutagePreventsClientDeposit() throws Exception {
        CUSTOMER.mode = CustomerHttpStub.Mode.UNAVAILABLE;

        mvc.perform(post("/accounts/{id}/operations", accountId(1L))
                .header(HttpHeaders.AUTHORIZATION, "Bearer owner-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"operationId":"8de14888-b2d6-4247-97b7-178e62ff3430","direction":"CREDIT","amount":100}
                    """))
                .andExpect(status().isServiceUnavailable());
    }

    private String accountId(long customerId) {
        return repository.findByCustomerId(customerId).get(0).getId();
    }

    public interface ProbeClient {
        @GetMapping("/probe")
        String probe();
    }

    private static Jwt simulatedJwt(String token) {
        String role = switch (token) {
            case "advisor-token" -> "ADVISOR";
            case "owner-token", "other-token", "unlinked-token" -> "CLIENT";
            case "unknown-token" -> "UNKNOWN";
            default -> throw new BadJwtException("Invalid simulated JWT");
        };
        Instant now = Instant.now();
        return Jwt.withTokenValue(token).header("alg", "RS256").subject(token + "-sub")
                .issuedAt(now).expiresAt(now.plusSeconds(300))
                .claim("realm_access", Map.of("roles", List.of(role))).build();
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class SimulatedJwtConfiguration {
        @Bean
        JwtDecoder simulatedJwtDecoder() {
            return EbankAuthorizationTest::simulatedJwt;
        }
    }
}
