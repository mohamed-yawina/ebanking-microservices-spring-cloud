package ma.emsi.ebankservice.ledger;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.*;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.UUID;

import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/internal/statements/operations")
@RequiredArgsConstructor
public class StatementOperationsController {

    private final JdbcTemplate db;

    public record StatementOperation(
            long ledgerSequence,
            String accountId,
            Long customerId,
            UUID operationId,
            String direction,
            BigDecimal amount,
            Instant bookedAt,
            BigDecimal previousBalance,
            BigDecimal resultingBalance
    ) {}

    @GetMapping
    @Transactional(readOnly = true)
    public List<StatementOperation> operations(
            @RequestParam String month,
            @RequestParam(defaultValue = "0") long after,
            @RequestParam(defaultValue = "500") int limit) {

        YearMonth period;

        try {
            period = YearMonth.parse(month);
        } catch (DateTimeParseException ex) {
            throw new ResponseStatusException(
                    BAD_REQUEST, "Expected month format: YYYY-MM");
        }

        if (after < 0 || limit < 1 || limit > 1000
                || period.getYear() < 1900
                || period.isAfter(YearMonth.now(ZoneOffset.UTC))) {
            throw new ResponseStatusException(BAD_REQUEST);
        }

        var start = period.atDay(1)
                .atStartOfDay().atOffset(ZoneOffset.UTC);

        var end = period.plusMonths(1).atDay(1)
                .atStartOfDay().atOffset(ZoneOffset.UTC);

        Long unknownOwners = db.queryForObject("""
                select count(*)
                from ledger l
                left join account_ownership o
                    on o.account_id = l.account
                where l.booked_at >= ?
                  and l.booked_at < ?
                  and o.account_id is null
                """, Long.class, start, end);

        if (unknownOwners == null || unknownOwners > 0) {
            throw new ResponseStatusException(
                    CONFLICT, "Unverified historical ownership");
        }

        return db.query("""
                select l.*, o.customer_id
                from ledger l
                join account_ownership o
                    on o.account_id = l.account
                where l.booked_at >= ?
                  and l.booked_at < ?
                  and l.seq > ?
                order by l.seq
                limit ?
                """,
                (rs, n) -> new StatementOperation(
                        rs.getLong("seq"),
                        rs.getString("account"),
                        rs.getLong("customer_id"),
                        rs.getObject("operation_id", UUID.class),
                        rs.getString("direction"),
                        rs.getBigDecimal("amount"),
                        rs.getTimestamp("booked_at").toInstant(),
                        rs.getBigDecimal("previous_balance"),
                        rs.getBigDecimal("resulting_balance")
                ),
                start, end, after, limit);
    }
}
