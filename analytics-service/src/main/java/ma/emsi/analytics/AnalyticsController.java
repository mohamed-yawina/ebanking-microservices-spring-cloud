package ma.emsi.analytics;

import org.apache.kafka.streams.*;
import org.apache.kafka.streams.errors.InvalidStateStoreException;
import org.apache.kafka.streams.state.QueryableStoreTypes;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import static ma.emsi.analytics.OperationStreams.*;

@RestController
class AnalyticsController {
    private final KafkaStreams streams;

    AnalyticsController(KafkaStreams streams) {
        this.streams = streams;
    }

    record Summary(String account, LocalDate from, LocalDate to, Totals totals) {}

    @GetMapping("/analytics/accounts/{id}")
    Summary summary(@PathVariable String id, @RequestParam LocalDate from, @RequestParam LocalDate to) {
        if (to.isBefore(from) || ChronoUnit.DAYS.between(from, to) > 365)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        if (streams.state() != KafkaStreams.State.RUNNING)
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
        try {
            var store = streams.store(StoreQueryParameters.fromNameAndType(TOTALS,
                    QueryableStoreTypes.<String, String>keyValueStore()));
            var sum = Totals.ZERO;
            try (var rows = store.range(id + "/" + from, id + "/" + to)) {
                while (rows.hasNext()) sum = sum.plus(read(rows.next().value));
            }
            return new Summary(id, from, to, sum);
        } catch (InvalidStateStoreException unavailable) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
        }
    }
}
