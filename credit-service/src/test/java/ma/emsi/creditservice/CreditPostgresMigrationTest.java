package ma.emsi.creditservice;

import ma.emsi.creditservice.entities.CreditRequest;
import ma.emsi.creditservice.enums.CreditStatus;
import ma.emsi.creditservice.enums.SubmissionChannel;
import ma.emsi.creditservice.repositories.CreditRequestRepository;
import org.flywaydb.core.Flyway;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;

import java.math.BigDecimal;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

// Runs only against an explicitly provided, isolated empty test database.
@EnabledIfEnvironmentVariable(named = "CREDIT_TEST_DB_URL", matches = ".+")
class CreditPostgresMigrationTest {
    @Test
    void flywaySchemaConstraintsJpaMappingAndRepositoryQueries() throws Exception {
        String url = System.getenv("CREDIT_TEST_DB_URL");
        String user = System.getenv("CREDIT_TEST_DB_USERNAME");
        String password = System.getenv("CREDIT_TEST_DB_PASSWORD");
        assertTrue(url.endsWith("/credit_test"), "A dedicated credit_test database is required");
        var flyway = Flyway.configure().dataSource(url, user, password).locations("classpath:db/migration").load();
        assertEquals(1, flyway.migrate().migrationsExecuted);
        flyway.validate();

        Instant submitted = Instant.parse("2026-01-02T10:00:00Z");
        var configuration = new Configuration().addAnnotatedClass(CreditRequest.class)
                .setProperty("hibernate.connection.url", url)
                .setProperty("hibernate.connection.username", user)
                .setProperty("hibernate.connection.password", password)
                .setProperty("hibernate.hbm2ddl.auto", "validate");
        UUID id;
        try (var factory = configuration.buildSessionFactory()) {
            try (var session = factory.openSession()) {
                var transaction = session.beginTransaction();
                var repository = new JpaRepositoryFactory(session).getRepository(CreditRequestRepository.class);
                var request = repository.saveAndFlush(new CreditRequest("TEST-REFERENCE", 42L,
                        new BigDecimal("123.456"), 12, SubmissionChannel.ANGULAR, submitted));
                id = request.getId();
                assertNotNull(id);
                assertEquals(0L, request.getVersion());
                transaction.commit();
            }
            try (var session = factory.openSession()) {
                var transaction = session.beginTransaction();
                var repository = new JpaRepositoryFactory(session).getRepository(CreditRequestRepository.class);
                var page = PageRequest.of(0, 10);
                var request = repository.findByReference("TEST-REFERENCE").orElseThrow();
                assertEquals(new BigDecimal("123.456"), request.getAmount());
                assertEquals(submitted, request.getSubmittedAt());
                assertEquals(id, repository.findByReferenceAndCustomerId("TEST-REFERENCE", 42L).orElseThrow().getId());
                assertTrue(repository.findByIdAndCustomerId(id, 43L).isEmpty());
                assertEquals(1, repository.findByCustomerId(42L, page).getTotalElements());
                assertEquals(1, repository.findByStatus(CreditStatus.PENDING, page).getTotalElements());
                assertEquals(1, repository.findBySubmittedAtGreaterThanEqualAndSubmittedAtLessThan(submitted, submitted.plusSeconds(1), page).getTotalElements());
                assertEquals(1, repository.findByCustomerIdAndSubmittedAtGreaterThanEqualAndSubmittedAtLessThan(42L, submitted, submitted.plusSeconds(1), page).getTotalElements());
                assertEquals(0, repository.findBySubmittedAtGreaterThanEqualAndSubmittedAtLessThan(submitted.minusSeconds(1), submitted, page).getTotalElements());
                request.recordDecision(CreditStatus.ACCEPTED, submitted.plusSeconds(1), "advisor-test", null);
                repository.saveAndFlush(request);
                assertEquals(1L, request.getVersion());
                transaction.commit();
            }
        }
        try (var connection = DriverManager.getConnection(url, user, password);
             var statement = connection.createStatement()) {
            for (String invalid : new String[]{"amount = 0", "amount = 'NaN'::numeric", "amount = 'Infinity'::numeric",
                    "duration_months = 0", "customer_id = 0", "status = 'UNKNOWN'", "channel = 'UNKNOWN'", "status = 'PENDING'",
                    "status = 'REFUSED', decision_reason = NULL", "advisor_subject = '   '", "decided_at = submitted_at - interval '1 second'"}) {
                SQLException error = assertThrows(SQLException.class, () -> statement.executeUpdate("UPDATE credit_requests SET " + invalid));
                assertEquals("23514", error.getSQLState(), invalid);
            }
            SQLException duplicate = assertThrows(SQLException.class, () -> statement.executeUpdate("""
                    INSERT INTO credit_requests (id, reference, customer_id, amount, duration_months, channel, submitted_at)
                    VALUES ('a0000000-0000-0000-0000-000000000001', 'TEST-REFERENCE', 42, 1, 1, 'TELEGRAM', now())
                    """));
            assertEquals("23505", duplicate.getSQLState());
        }
    }
}
