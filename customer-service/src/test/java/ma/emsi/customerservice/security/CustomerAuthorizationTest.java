package ma.emsi.customerservice.security;

import ma.emsi.customerservice.entities.Customer;
import ma.emsi.customerservice.repositories.CustomerRepository;
import ma.emsi.customerservice.services.CustomerIdentityProvisioning;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// The decoder is simulated; Spring Security filters, MVC and H2 persistence are real.
@Import(CustomerAuthorizationTest.SimulatedJwtConfiguration.class)
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:customer-authorization-test")
@Transactional
class CustomerAuthorizationTest extends CustomerSecurityTestSupport {

    @Autowired
    private CustomerRepository repository;

    @Autowired
    private CustomerIdentityProvisioning provisioning;

    @Test
    void publicHealthHasNoSensitiveDetails() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist())
                .andExpect(jsonPath("$.details").doesNotExist());
    }

    @Test
    void missingAndInvalidTokensAreUnauthorized() throws Exception {
        mvc.perform(get("/customers/1")).andExpect(status().isUnauthorized());
        mvc.perform(get("/customers/1").header(HttpHeaders.AUTHORIZATION, "Bearer invalid-token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void clientCanReadOwnProfileWithoutExposingSubject() throws Exception {
        mvc.perform(get("/customers/1").header(HttpHeaders.AUTHORIZATION, "Bearer owner-token"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.name").value("Mohamed"))
                .andExpect(jsonPath("$.keycloakSubject").doesNotExist());
    }

    @ParameterizedTest
    @ValueSource(longs = {2, 3, 999999})
    void otherUnlinkedAndMissingResourcesReturnSameForbidden(long id) throws Exception {
        mvc.perform(get("/customers/{id}", id).header(HttpHeaders.AUTHORIZATION, "Bearer owner-token")
                        .header("X-User-Id", "2").param("sub", "test-other-sub"))
                .andExpect(status().isForbidden());
    }

    @Test
    void unassociatedSubjectCannotUseMatchingNameOrEmail() throws Exception {
        mvc.perform(get("/customers/1").header(HttpHeaders.AUTHORIZATION, "Bearer unlinked-token"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/customers/me").header(HttpHeaders.AUTHORIZATION, "Bearer unlinked-token"))
                .andExpect(status().isForbidden());
    }

    @Test
    void meUsesValidatedSubjectOnly() throws Exception {
        mvc.perform(get("/customers/me").header(HttpHeaders.AUTHORIZATION, "Bearer owner-token")
                        .param("sub", "test-other-sub").header("X-User-Id", "2"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(1));
        mvc.perform(get("/customers/me").header(HttpHeaders.AUTHORIZATION, "Bearer other-token"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(2));
    }

    @ParameterizedTest
    @CsvSource({"GET,/customers", "POST,/customers", "PUT,/customers/1", "DELETE,/customers/1"})
    void clientCannotListOrWrite(String method, String path) throws Exception {
        mvc.perform(request(HttpMethod.valueOf(method), path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer owner-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"changed\",\"keycloakSubject\":\"test-other-sub\"}"))
                .andExpect(status().isForbidden());
        assertThat(repository.findById(1L).orElseThrow().getKeycloakSubject()).isEqualTo("test-owner-sub");
    }

    @Test
    void advisorCanListAndReadAnyCustomerButCannotUseMe() throws Exception {
        mvc.perform(get("/customers").header(HttpHeaders.AUTHORIZATION, "Bearer advisor-token"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].keycloakSubject").doesNotExist());
        mvc.perform(get("/customers/3").header(HttpHeaders.AUTHORIZATION, "Bearer advisor-token"))
                .andExpect(status().isOk());
        mvc.perform(get("/customers/999999").header(HttpHeaders.AUTHORIZATION, "Bearer advisor-token"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/customers/me").header(HttpHeaders.AUTHORIZATION, "Bearer advisor-token"))
                .andExpect(status().isForbidden());
    }

    @Test
    void ordinaryAdvisorCreationIgnoresIdAndAssociation() throws Exception {
        mvc.perform(post("/customers").header(HttpHeaders.AUTHORIZATION, "Bearer advisor-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":1,\"name\":\"New customer\",\"email\":\"new@example.test\",\"keycloakSubject\":\"injected-sub\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.keycloakSubject").doesNotExist());
        assertThat(repository.findByKeycloakSubject("injected-sub")).isEmpty();
        assertThat(repository.findAll()).anyMatch(customer -> "New customer".equals(customer.getName())
                && customer.getKeycloakSubject() == null);
    }

    @Test
    void advisorCanUpdateOrdinaryFieldsButCannotChangeOrClearAssociation() throws Exception {
        mvc.perform(put("/customers/1").header(HttpHeaders.AUTHORIZATION, "Bearer advisor-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":2,\"name\":\"Updated\",\"email\":\"updated@example.test\",\"keycloakSubject\":\"injected-sub\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.name").value("Updated"))
                .andExpect(jsonPath("$.keycloakSubject").doesNotExist());
        mvc.perform(put("/customers/1").header(HttpHeaders.AUTHORIZATION, "Bearer advisor-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Updated again\",\"email\":\"updated@example.test\",\"keycloakSubject\":null}"))
                .andExpect(status().isOk());
        assertThat(repository.findById(1L).orElseThrow().getKeycloakSubject()).isEqualTo("test-owner-sub");
    }

    @Test
    void advisorCanDeleteCustomer() throws Exception {
        mvc.perform(delete("/customers/3").header(HttpHeaders.AUTHORIZATION, "Bearer advisor-token"))
                .andExpect(status().isNoContent());
        assertThat(repository.findById(3L)).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"GET,/actuator/info", "GET,/h2-console", "GET,/v3/api-docs", "GET,/customers/1/extra",
            "PATCH,/customers/1", "PUT,/customers/me", "DELETE,/customers/me", "POST,/customers/me"})
    void undeclaredRoutesAreForbidden(String method, String path) throws Exception {
        mvc.perform(request(HttpMethod.valueOf(method), path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer advisor-token"))
                .andExpect(status().isForbidden());
    }

    @Test
    void unknownRolesAreForbiddenAndNoSessionIsCreated() throws Exception {
        mvc.perform(get("/customers/1").header(HttpHeaders.AUTHORIZATION, "Bearer unknown-token"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/customers/1").header(HttpHeaders.AUTHORIZATION, "Bearer owner-token"))
                .andExpect(status().isOk()).andExpect(cookie().doesNotExist("JSESSIONID"));
        mvc.perform(get("/customers/1")).andExpect(status().isUnauthorized());
    }

    @Test
    void multipleUnassociatedCustomersAreAllowed() {
        repository.saveAndFlush(Customer.builder().name("Unassociated A").build());
        repository.saveAndFlush(Customer.builder().name("Unassociated B").build());
        assertThat(repository.findAll().stream().filter(customer -> customer.getKeycloakSubject() == null).count())
                .isGreaterThanOrEqualTo(3L);
    }

    @Test
    void databaseRejectsDuplicateNonNullSubject() {
        assertThatThrownBy(() -> repository.saveAndFlush(Customer.builder().name("Duplicate")
                .keycloakSubject("test-owner-sub").build())).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void operatorProvisioningIsExplicitAndIdempotent() {
        provisioning.provision("3=test-third-sub");
        provisioning.provision("3=test-third-sub");
        assertThat(repository.findByKeycloakSubject("test-third-sub").orElseThrow().getId()).isEqualTo(3L);
    }

    @Test
    void operatorCannotReplaceAnExistingAssociation() {
        assertThatThrownBy(() -> provisioning.provision("1=test-replacement-sub"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void operatorCannotAssignAnAlreadyAssociatedSubject() {
        assertThatThrownBy(() -> provisioning.provision("3=test-owner-sub"))
                .isInstanceOf(IllegalStateException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"3=", "-3=test-sub", "invalid=test-sub", "3=test-sub;3=other-sub", "2=test-sub;3=test-sub"})
    void operatorRejectsInvalidOrDuplicateConfiguration(String configuration) {
        assertThatThrownBy(() -> provisioning.provision(configuration)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void operatorProvisioningRollsBackEntireBatchOnUnknownCustomer() {
        assertThatThrownBy(() -> provisioning.provision("3=test-third-sub;999999=test-missing-sub"))
                .isInstanceOf(IllegalStateException.class);
        assertThat(repository.findById(3L).orElseThrow().getKeycloakSubject()).isNull();
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class SimulatedJwtConfiguration {

        @Bean
        JwtDecoder simulatedJwtDecoder() {
            return token -> {
                String subject = switch (token) {
                    case "owner-token" -> "test-owner-sub";
                    case "other-token" -> "test-other-sub";
                    case "unlinked-token", "advisor-token", "unknown-token" -> "test-unlinked-sub";
                    default -> throw new BadJwtException("Invalid simulated token");
                };
                String role = switch (token) {
                    case "advisor-token" -> "ADVISOR";
                    case "unknown-token" -> "UNKNOWN";
                    default -> "CLIENT";
                };
                Instant now = Instant.now();
                return Jwt.withTokenValue(token).header("alg", "RS256").subject(subject)
                        .issuedAt(now).expiresAt(now.plusSeconds(300))
                        .claim("realm_access", Map.of("roles", List.of(role)))
                        .claim("preferred_username", "Mohamed").claim("email", "mohamed@gmail.com").build();
            };
        }
    }
}
