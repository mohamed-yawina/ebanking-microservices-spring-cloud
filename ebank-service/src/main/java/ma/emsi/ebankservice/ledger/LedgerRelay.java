package ma.emsi.ebankservice.ledger;

import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;
import java.util.concurrent.ExecutionException;

@Component
@EnableScheduling
@ConditionalOnProperty(name = "bank.kafka.bootstrap")
@org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty(name = "bank.relay.enabled", matchIfMissing = true)
class LedgerRelay implements AutoCloseable {
    private final KafkaProducer<String, String> producer;
    private final JdbcTemplate db;
    private final JsonMapper json = JsonMapper.builder().build();

    LedgerRelay(JdbcTemplate db, @Value("${bank.kafka.bootstrap}") String brokers) {
        this.db = db;
        producer = new KafkaProducer<>(Map.of("bootstrap.servers", brokers, "acks", "all",
                "enable.idempotence", true), new StringSerializer(), new StringSerializer());
    }

    // Independent READ_COMMITTED connection. On failure the next poll retries the same ID.
    @Scheduled(fixedDelay = 1000)
    void publish() {
        for (var entry : db.query("select * from ledger where published_at is null order by seq limit 100", Ledger.ROW)) {
            var event = Map.of("operationId", entry.operationId(), "direction", entry.direction(),
                    "amount", entry.amount().toPlainString(), "bookedAt", entry.bookedAt().toString());
            try {
                producer.send(new ProducerRecord<>("bank.operations.v1", entry.account(), json.writeValueAsString(event))).get();
                db.update("update ledger set published_at=current_timestamp where seq=?", entry.seq());
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return;
            } catch (ExecutionException ex) {
                LoggerFactory.getLogger(getClass()).warn("Kafka delivery pending: {}", ex.getCause().getClass().getSimpleName());
                return;
            }
        }
    }

    public void close() {
        producer.close();
    }
}
