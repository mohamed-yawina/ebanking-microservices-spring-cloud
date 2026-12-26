package ma.emsi.analytics;

import org.apache.kafka.common.serialization.Serdes;
import org.apache.kafka.streams.*;
import org.apache.kafka.streams.kstream.Consumed;
import org.apache.kafka.streams.processor.api.*;
import org.apache.kafka.streams.state.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;

@Configuration
class OperationStreams {
    static final String TOTALS = "daily-totals";
    private static final String SEEN = "processed-operations";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    record Event(UUID operationId, String direction, String amount, String bookedAt) {}

    record Totals(long count, BigDecimal debit, BigDecimal credit) {
        static final Totals ZERO = new Totals(0, BigDecimal.ZERO, BigDecimal.ZERO);

        Totals plus(Totals other) {
            return new Totals(Math.addExact(count, other.count), debit.add(other.debit), credit.add(other.credit));
        }
    }

    static Topology topology() {
        StreamsBuilder builder = new StreamsBuilder();
        for (String name : List.of(TOTALS, SEEN)) {
            builder.addStateStore(Stores.keyValueStoreBuilder(Stores.persistentKeyValueStore(name),
                    Serdes.String(), Serdes.String()));
        }
        builder.stream("bank.operations.v1", Consumed.with(Serdes.String(), Serdes.String()))
                .processValues(Counter::new, TOTALS, SEEN);
        return builder.build();
    }

    static class Counter implements FixedKeyProcessor<String, String, Void> {
        private KeyValueStore<String, String> seen;
        private KeyValueStore<String, String> totals;

        public void init(FixedKeyProcessorContext<String, Void> context) {
            seen = context.getStateStore(SEEN);
            totals = context.getStateStore(TOTALS);
        }

        public void process(FixedKeyRecord<String, String> record) {
            Event event = JSON.readValue(record.value(), Event.class);
            String id = record.key() + "/" + Objects.requireNonNull(event.operationId());
            if (seen.get(id) != null) return;
            BigDecimal amount = new BigDecimal(event.amount());
            if (amount.signum() <= 0) throw new IllegalArgumentException("Invalid amount");
            Totals delta = switch (event.direction()) {
                case "DEBIT" -> new Totals(1, amount, BigDecimal.ZERO);
                case "CREDIT" -> new Totals(1, BigDecimal.ZERO, amount);
                default -> throw new IllegalArgumentException("Unknown direction");
            };
            String key = record.key() + "/" + Instant.parse(event.bookedAt()).atZone(ZoneOffset.UTC).toLocalDate();
            totals.put(key, JSON.writeValueAsString(read(totals.get(key)).plus(delta)));
            seen.put(id, "1");
        }
    }

    static Totals read(String value) {
        return value == null ? Totals.ZERO : JSON.readValue(value, Totals.class);
    }

    @Bean(initMethod = "start", destroyMethod = "close")
    KafkaStreams analytics(@Value("${bank.kafka.bootstrap}") String brokers,
                            @Value("${bank.state:./data/streams}") String directory) {
        Properties config = new Properties();
        config.put(StreamsConfig.APPLICATION_ID_CONFIG, "bank-analytics-v1");
        config.put(StreamsConfig.BOOTSTRAP_SERVERS_CONFIG, brokers);
        config.put(StreamsConfig.STATE_DIR_CONFIG, directory);
        config.put(StreamsConfig.PROCESSING_GUARANTEE_CONFIG, StreamsConfig.EXACTLY_ONCE_V2);
        config.put(StreamsConfig.REPLICATION_FACTOR_CONFIG, 1);
        config.put("auto.offset.reset", "earliest");
        return new KafkaStreams(topology(), config);
    }
}
