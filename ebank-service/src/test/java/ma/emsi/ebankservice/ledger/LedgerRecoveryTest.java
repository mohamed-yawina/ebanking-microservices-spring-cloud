package ma.emsi.ebankservice.ledger;

import ma.emsi.ebankservice.EbankServiceApplication;
import ma.emsi.ebankservice.repositories.BankAccountRepository;
import org.apache.kafka.clients.consumer.*;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.test.EmbeddedKafkaKraftBroker;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.nio.file.*;
import java.time.*;
import java.util.*;

import static org.assertj.core.api.Assertions.*;

class LedgerRecoveryTest {
    private ConfigurableApplicationContext start(Path dir, String snapshot, String brokers) {
        return new SpringApplicationBuilder(EbankServiceApplication.class).run(
                "--spring.config.location=optional:classpath:/recovery.properties",
                "--spring.cloud.config.enabled=false", "--spring.cloud.config.import-check.enabled=false",
                "--spring.cloud.discovery.enabled=false", "--eureka.client.enabled=false",
                "--spring.cloud.openfeign.client.config.customer-service.url=http://localhost:1",
                "--spring.security.oauth2.resourceserver.jwt.jwk-set-uri=http://localhost:1/certs",
                "--spring.security.oauth2.resourceserver.jwt.issuer-uri=http://localhost:1/realms/test",
                "--server.port=0", "--spring.sql.init.mode=always", "--spring.jpa.hibernate.ddl-auto=update",
                "--spring.datasource.url=jdbc:h2:file:" + dir.resolve("bank").toAbsolutePath(),
                "--bank.require-accounts=true", "--bank.snapshot=" + snapshot,
                "--bank.relay.enabled=" + !brokers.isBlank(),
                "--bank.kafka.bootstrap=" + brokers);
    }

    @Test
    void restartPublishesOnlyCommittedEntries(@TempDir Path dir) throws Exception {
        Path source = dir.resolve("snapshot.json");
        Files.writeString(source, """
                [{"id":"A","balance":1000.1234567890123,"customerId":1,"type":"CURRENT_ACCOUNT","createdAt":"2025-01-01"}]
                """);
        var broker = new EmbeddedKafkaKraftBroker(1, 1, "bank.operations.v1");
        var operation = new Ledger.Request(UUID.randomUUID(), Ledger.Direction.DEBIT, new BigDecimal("100.12"));
        try {
            broker.afterPropertiesSet();
            try (var app = start(dir, source.toString(), "")) {
                Ledger ledger = app.getBean(Ledger.class);
                assertThatThrownBy(() -> ledger.post("A", new Ledger.Request(UUID.randomUUID(),
                        Ledger.Direction.DEBIT, new BigDecimal("2000")))).isInstanceOf(ResponseStatusException.class);
                var entry = ledger.post("A", operation);
                assertThat(entry.resultingBalance()).isEqualByComparingTo("900.0034567890123");
                assertThat(app.getBean(JdbcTemplate.class).queryForObject(
                        "select count(*) from ledger where published_at is null", Long.class)).isEqualTo(1L);
            }
            String brokers = broker.getBrokersAsString();
            try (var app = start(dir, "", brokers);
                 var consumer = new KafkaConsumer<String,String>(Map.of("bootstrap.servers", brokers, "group.id",
                         "ledger-recovery", "auto.offset.reset", "earliest"), new StringDeserializer(), new StringDeserializer())) {
                Ledger ledger = app.getBean(Ledger.class);
                assertThat(ledger.post("A", operation).operationId()).isEqualTo(operation.operationId());
                assertThat(app.getBean(BankAccountRepository.class).findById("A").orElseThrow().getBalance())
                        .isEqualByComparingTo("900.0034567890123");
                consumer.subscribe(List.of("bank.operations.v1"));
                var records = consumer.poll(Duration.ofSeconds(30));
                assertThat(records.count()).isOne();
                var record = records.iterator().next();
                assertThat(record.key()).isEqualTo("A");
                var event = JsonMapper.builder().build().readTree(record.value());
                assertThat(event.get("operationId").asString()).isEqualTo(operation.operationId().toString());
                assertThat(event.get("direction").asString()).isEqualTo("DEBIT");
                assertThat(new BigDecimal(event.get("amount").asString())).isEqualByComparingTo("100.12");
                assertThat(Instant.parse(event.get("bookedAt").asString())).isNotNull();
                assertThat(ledger.history("A", 0)).hasSize(1);
            }
        } finally {
            broker.destroy();
        }
    }
}
