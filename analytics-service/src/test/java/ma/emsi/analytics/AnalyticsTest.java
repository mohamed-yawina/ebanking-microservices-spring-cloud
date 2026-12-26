package ma.emsi.analytics;

import org.apache.kafka.clients.producer.*;
import org.apache.kafka.common.serialization.StringSerializer;
import org.apache.kafka.streams.KafkaStreams;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.kafka.test.EmbeddedKafkaKraftBroker;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.*;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.config.location=optional:classpath:/analytics-test.properties",
        "spring.cloud.config.enabled=false", "spring.cloud.config.import-check.enabled=false",
        "eureka.client.enabled=false", "spring.cloud.discovery.enabled=false"
})
@AutoConfigureMockMvc
class AnalyticsTest {
    @MockitoBean KafkaStreams analytics;
    @MockitoBean JwtDecoder decoder;
    @Autowired MockMvc mvc;

    @Test
    void advisorOnly() throws Exception {
        String url = "/analytics/accounts/A?from=2026-03-01&to=2026-03-31";
        mvc.perform(get(url)).andExpect(status().isUnauthorized());
        for (String role : List.of("CLIENT", "ADVISOR")) {
            when(decoder.decode(role)).thenReturn(Jwt.withTokenValue(role).header("alg", "RS256").subject("test")
                    .claim("realm_access", Map.of("roles", List.of(role))).build());
            mvc.perform(get(url).header("Authorization", "Bearer " + role))
                    .andExpect(role.equals("CLIENT") ? status().isForbidden() : status().isServiceUnavailable());
        }
    }

    @Test
    void realBrokerReplayAndRestore(@TempDir Path temp) throws Exception {
        var broker = new EmbeddedKafkaKraftBroker(1, 1, "bank.operations.v1");
        broker.brokerProperties(Map.of("transaction.state.log.replication.factor","1",
                "transaction.state.log.min.isr","1", "offsets.topic.replication.factor","1",
                "group.initial.rebalance.delay.ms","0"));
        try {
            broker.afterPropertiesSet();
            String brokers = broker.getBrokersAsString();
            try (var producer = new KafkaProducer<String,String>(Map.of("bootstrap.servers", brokers),
                    new StringSerializer(), new StringSerializer())) {
                String debit = event("DEBIT","0.10","2026-03-01");
                send(producer, "A", debit);
                send(producer, "B", event("CREDIT","200","2026-03-01"));
                send(producer, "A", event("CREDIT","100","2026-04-01"));
                send(producer, "A", event("CREDIT","0.20","2026-03-31"));
                try (var streams = new OperationStreams().analytics(brokers, temp.resolve("first").toString())) {
                    streams.start();
                    checkSummary(streams, 2, "0.10");
                }
                send(producer, "A", debit);
                send(producer, "A", event("DEBIT","0.30","2026-03-02"));
                try (var restored = new OperationStreams().analytics(brokers, temp.resolve("restored").toString())) {
                    restored.start();
                    checkSummary(restored, 3, "0.40");
                }
            }
        } finally {
            broker.destroy();
        }
    }

    private static void checkSummary(KafkaStreams streams, long count, String debit) throws InterruptedException {
        var api = new AnalyticsController(streams);
        Instant end = Instant.now().plusSeconds(60);
        while (Instant.now().isBefore(end)) {
            if (streams.state() == KafkaStreams.State.RUNNING) {
                var totals = api.summary("A", LocalDate.parse("2026-03-01"), LocalDate.parse("2026-03-31")).totals();
                if (totals.count() >= count) {
                    assertThat(totals.count()).isEqualTo(count);
                    assertThat(totals.debit()).isEqualByComparingTo(new BigDecimal(debit));
                    assertThat(totals.credit()).isEqualByComparingTo("0.20");
                    return;
                }
            }
            Thread.sleep(200);
        }
        throw new AssertionError("Missing aggregate");
    }

    private static String event(String direction, String amount, String day) {
        return """
                {"operationId":"%s","direction":"%s","amount":"%s","bookedAt":"%sT00:00:00Z"}
                """.formatted(UUID.randomUUID(), direction, amount, day);
    }

    private static void send(KafkaProducer<String,String> producer, String key, String value) throws Exception {
        producer.send(new ProducerRecord<>("bank.operations.v1", key, value)).get();
    }
}
