package ma.emsi.creditservice;

import ma.emsi.creditservice.dto.CreditDecisionDTO;
import ma.emsi.creditservice.dto.CreditRequestCreateDTO;
import ma.emsi.creditservice.dto.CreditRequestResponseDTO;
import ma.emsi.creditservice.enums.CreditStatus;
import ma.emsi.creditservice.enums.SubmissionChannel;
import ma.emsi.creditservice.exceptions.CreditConflictException;
import ma.emsi.creditservice.exceptions.CreditNotFoundException;
import ma.emsi.creditservice.exceptions.CreditValidationException;
import ma.emsi.creditservice.repositories.CreditRequestRepository;
import ma.emsi.creditservice.services.CreditAdvisorContext;
import ma.emsi.creditservice.services.CreditCustomerContext;
import ma.emsi.creditservice.services.CreditRequestService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "CREDIT_TEST_DB_URL", matches = ".+")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = {
        "spring.config.location=optional:classpath:/credit-service-test.properties",
        "spring.cloud.config.enabled=false", "spring.cloud.config.import-check.enabled=false",
        "spring.cloud.discovery.enabled=false", "eureka.client.enabled=false",
        "spring.security.oauth2.resourceserver.jwt.issuer-uri=http://localhost:65534/realms/test",
        "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=http://localhost:65534/realms/test/protocol/openid-connect/certs",
        "spring.security.oauth2.resourceserver.jwt.audiences=ebanking-api",
        "spring.jpa.open-in-view=false",
        "spring.jpa.hibernate.ddl-auto=validate", "spring.flyway.enabled=true",
        "spring.flyway.schemas=credit_service_test", "spring.flyway.default-schema=credit_service_test",
        "spring.jpa.properties.hibernate.default_schema=credit_service_test"
})
class CreditRequestServiceTest {
    private static final CreditCustomerContext CLIENT = new CreditCustomerContext(101L, SubmissionChannel.ANGULAR);
    private static final CreditCustomerContext OTHER = new CreditCustomerContext(102L, SubmissionChannel.TELEGRAM);
    private static final CreditAdvisorContext ADVISOR = new CreditAdvisorContext("advisor-test");
    private static final CreditRequestCreateDTO INPUT = new CreditRequestCreateDTO(new BigDecimal("125.25"), 12);

    @Autowired CreditRequestService service;
    @Autowired CreditRequestRepository repository;
    @Autowired PlatformTransactionManager transactionManager;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        String url = System.getenv("CREDIT_TEST_DB_URL");
        if (url == null || !url.endsWith("/credit_test")) {
            throw new IllegalStateException("An isolated credit_test database is required");
        }
        registry.add("spring.datasource.url", () -> url);
        registry.add("spring.datasource.username", () -> System.getenv("CREDIT_TEST_DB_USERNAME"));
        registry.add("spring.datasource.password", () -> System.getenv("CREDIT_TEST_DB_PASSWORD"));
    }

    @Test
    void createsPendingFromBothTrustedChannelsWithUniqueServerReferences() {
        var first = service.create(CLIENT, INPUT);
        var second = service.create(OTHER, INPUT);
        assertNotEquals(first.id(), second.id());
        assertNotEquals(first.reference(), second.reference());
        assertEquals(CreditStatus.PENDING, first.status());
        assertEquals(101L, first.customerId());
        assertEquals(SubmissionChannel.ANGULAR, first.channel());
        assertEquals(102L, second.customerId());
        assertEquals(SubmissionChannel.TELEGRAM, second.channel());
        assertEquals(INPUT.amount(), first.amount());
        assertEquals(INPUT.durationMonths(), first.durationMonths());
        assertNotNull(first.submittedAt());
        assertNull(first.decidedAt());
        assertNull(first.advisorSubject());
        assertEquals(0L, first.version());
    }

    @Test
    void rejectsInvalidInputAndMissingContextWithoutWriting() {
        long before = repository.count();
        assertThrows(CreditValidationException.class, () -> service.create(CLIENT, new CreditRequestCreateDTO(BigDecimal.ZERO, 12)));
        assertThrows(CreditValidationException.class, () -> service.create(CLIENT, new CreditRequestCreateDTO(BigDecimal.ONE, 0)));
        assertThrows(CreditValidationException.class, () -> service.create(null, INPUT));
        assertThrows(CreditValidationException.class, () -> new CreditCustomerContext(0L, SubmissionChannel.ANGULAR));
        assertThrows(CreditValidationException.class, () -> new CreditAdvisorContext(" "));
        assertEquals(before, repository.count());
    }

    @Test
    void isolatesPersonalReadsAndAllowsAdvisorSearch() {
        var own = service.create(CLIENT, INPUT);
        var foreign = service.create(OTHER, INPUT);
        assertEquals(own.id(), service.getOwnById(CLIENT, own.id()).id());
        assertEquals(own.id(), service.getOwnByReference(CLIENT, own.reference()).id());
        assertThrows(CreditNotFoundException.class, () -> service.getOwnById(CLIENT, foreign.id()));
        assertThrows(CreditNotFoundException.class, () -> service.getOwnByReference(CLIENT, foreign.reference()));
        assertThrows(CreditNotFoundException.class, () -> service.getOwnById(CLIENT, java.util.UUID.randomUUID()));
        assertTrue(service.listOwn(CLIENT, PageRequest.of(0, 100)).stream().allMatch(row -> row.customerId().equals(CLIENT.customerId())));
        assertEquals(foreign.id(), service.getByReference(ADVISOR, foreign.reference()).id());
        assertThrows(CreditValidationException.class, () -> service.getByReference(null, own.reference()));
    }

    @Test
    void advisorFiltersAndPaginatesByCustomerStatusAndPeriodTogether() {
        var context = new CreditCustomerContext(103L, SubmissionChannel.ANGULAR);
        Instant from = Instant.now().minusSeconds(1);
        var first = service.create(context, INPUT);
        var second = service.create(context, INPUT);
        service.decide(ADVISOR, second.id(), new CreditDecisionDTO(CreditStatus.ACCEPTED, null));
        service.create(OTHER, INPUT);
        Instant to = Instant.now().plusSeconds(1);
        var pending = service.listForAdvisor(ADVISOR, context.customerId(), CreditStatus.PENDING, from, to, PageRequest.of(0, 1));
        assertEquals(1, pending.getTotalElements());
        assertEquals(first.id(), pending.getContent().get(0).id());
        var all = service.listForAdvisor(ADVISOR, context.customerId(), null, from, to, PageRequest.of(0, 1));
        var next = service.listForAdvisor(ADVISOR, context.customerId(), null, from, to, PageRequest.of(1, 1));
        assertEquals(2, all.getTotalElements());
        assertNotEquals(all.getContent().get(0).id(), next.getContent().get(0).id());
        assertThrows(CreditValidationException.class, () -> service.listForAdvisor(ADVISOR, null, null, to, from, PageRequest.of(0, 1)));
    }

    @Test
    void advisorChannelFilterAndDecisionByReference() {
        var angular = new CreditCustomerContext(104L, SubmissionChannel.ANGULAR);
        var telegram = new CreditCustomerContext(104L, SubmissionChannel.TELEGRAM);
        var first = service.create(angular, INPUT);
        var second = service.create(telegram, INPUT);
        var results = service.listForAdvisor(ADVISOR, 104L, CreditStatus.PENDING, SubmissionChannel.TELEGRAM,
                null, null, PageRequest.of(0, 10));
        assertEquals(1, results.getTotalElements());
        assertEquals(second.id(), results.getContent().get(0).id());
        var decided = service.decideByReference(ADVISOR, first.reference(), new CreditDecisionDTO(CreditStatus.ACCEPTED, null));
        assertEquals(first.id(), decided.id());
        assertEquals(CreditStatus.ACCEPTED, decided.status());
        assertThrows(CreditConflictException.class, () -> service.decideByReference(ADVISOR, first.reference(),
                new CreditDecisionDTO(CreditStatus.REFUSED, "Reason")));
    }

    @Test
    void recordsDecisionAndRejectsInvalidOrRepeatedDecision() {
        var accepted = service.create(CLIENT, INPUT);
        var refused = service.create(OTHER, INPUT);
        assertThrows(CreditValidationException.class, () -> service.decide(ADVISOR, refused.id(), new CreditDecisionDTO(CreditStatus.REFUSED, " ")));
        assertThrows(CreditValidationException.class, () -> service.decide(ADVISOR, accepted.id(), new CreditDecisionDTO(CreditStatus.PENDING, null)));
        var decision = service.decide(ADVISOR, accepted.id(), new CreditDecisionDTO(CreditStatus.ACCEPTED, null));
        assertEquals(CreditStatus.ACCEPTED, decision.status());
        assertEquals(ADVISOR.subject(), decision.advisorSubject());
        assertFalse(decision.decidedAt().isBefore(decision.submittedAt()));
        assertEquals(1L, decision.version());
        assertThrows(CreditConflictException.class, () -> service.decide(ADVISOR, accepted.id(), new CreditDecisionDTO(CreditStatus.REFUSED, "Reason")));
        var rejection = service.decide(ADVISOR, refused.id(), new CreditDecisionDTO(CreditStatus.REFUSED, "Reason"));
        assertEquals(CreditStatus.REFUSED, rejection.status());
        assertEquals("Reason", rejection.decisionReason());
        assertEquals(CreditStatus.ACCEPTED, service.getOwnById(CLIENT, accepted.id()).status());
    }

    @Test
    void concurrentDecisionsHaveOneWinnerAndOneBusinessConflict() throws Exception {
        var request = service.create(CLIENT, INPUT);
        var barrier = new CyclicBarrier(2);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var accept = executor.submit(() -> concurrentDecision(request, barrier, ADVISOR,
                    new CreditDecisionDTO(CreditStatus.ACCEPTED, null)));
            var refuse = executor.submit(() -> concurrentDecision(request, barrier, new CreditAdvisorContext("advisor-second"),
                    new CreditDecisionDTO(CreditStatus.REFUSED, "Reason")));
            var first = accept.get(20, TimeUnit.SECONDS);
            var second = refuse.get(20, TimeUnit.SECONDS);
            assertTrue(first instanceof CreditConflictException ^ second instanceof CreditConflictException);
            var winner = first instanceof CreditRequestResponseDTO ? (CreditRequestResponseDTO) first : (CreditRequestResponseDTO) second;
            var persisted = service.getOwnById(CLIENT, request.id());
            assertEquals(winner.status(), persisted.status());
            assertEquals(winner.advisorSubject(), persisted.advisorSubject());
            assertEquals(1L, persisted.version());
        } finally {
            executor.shutdownNow();
        }
    }

    private Object concurrentDecision(CreditRequestResponseDTO request, CyclicBarrier barrier,
                                      CreditAdvisorContext advisor, CreditDecisionDTO decision) {
        try {
            return new TransactionTemplate(transactionManager).execute(transaction -> {
                var stale = repository.findById(request.id()).orElseThrow();
                assertEquals(0L, stale.getVersion());
                try {
                    barrier.await(10, TimeUnit.SECONDS);
                } catch (Exception exception) {
                    throw new IllegalStateException("Concurrency synchronization failed", exception);
                }
                return service.decide(advisor, request.id(), decision);
            });
        } catch (CreditConflictException conflict) {
            return conflict;
        }
    }
}
