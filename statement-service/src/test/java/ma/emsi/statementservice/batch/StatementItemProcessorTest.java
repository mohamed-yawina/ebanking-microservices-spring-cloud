package ma.emsi.statementservice.batch;

import ma.emsi.statementservice.dto.StatementOperation;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class StatementItemProcessorTest {

    private final StatementItemProcessor processor =
            new StatementItemProcessor();

    private final YearMonth month = YearMonth.of(2026, 12);

    private StatementOperation operation(
            long sequence, String direction,
            String amount, String previous, String resulting) {

        return new StatementOperation(
                sequence,
                "account-1",
                1L,
                UUID.randomUUID(),
                direction,
                new BigDecimal(amount),
                Instant.parse("2026-12-24T10:00:00Z"),
                new BigDecimal(previous),
                new BigDecimal(resulting)
        );
    }

    private AccountOperations input(StatementOperation... operations) {
        return new AccountOperations(
                "account-1", 1L, month, List.of(operations));
    }

    @Test
    void calculatesMonthlyStatement() {

        var result = processor.process(input(
                operation(1, "CREDIT", "500", "1000", "1500"),
                operation(2, "DEBIT", "200", "1500", "1300")
        ));

        var s = result.statement();

        assertEquals(new BigDecimal("1000"), s.openingBalance());
        assertEquals(new BigDecimal("1300"), s.closingBalance());
        assertEquals(new BigDecimal("500"), s.totalCredit());
        assertEquals(new BigDecimal("200"), s.totalDebit());
        assertEquals(2, s.operationCount());
        assertEquals(2, result.operations().size());
    }

    @Test
    void rejectsEmptyOperations() {
        assertThrows(IllegalStateException.class,
                () -> processor.process(input()));
    }

    @Test
    void rejectsIncorrectBalance() {
        assertThrows(IllegalStateException.class,
                () -> processor.process(input(
                        operation(1, "CREDIT", "500", "1000", "1600")
                )));
    }

    @Test
    void rejectsBrokenBalanceChain() {
        assertThrows(IllegalStateException.class,
                () -> processor.process(input(
                        operation(1, "CREDIT", "500", "1000", "1500"),
                        operation(2, "DEBIT", "200", "1600", "1400")
                )));
    }

    @Test
    void rejectsNegativeAmount() {
        assertThrows(IllegalStateException.class,
                () -> processor.process(input(
                        operation(1, "CREDIT", "-500", "1000", "500")
                )));
    }

    @Test
    void rejectsInvalidDirection() {
        assertThrows(IllegalStateException.class,
                () -> processor.process(input(
                        operation(1, "UNKNOWN", "500", "1000", "1500")
                )));
    }

    @Test
    void rejectsDuplicateSequence() {
        assertThrows(IllegalStateException.class,
                () -> processor.process(input(
                        operation(1, "CREDIT", "500", "1000", "1500"),
                        operation(1, "DEBIT", "200", "1500", "1300")
                )));
    }

    @Test
    void rejectsDuplicateOperation() {
        var op = operation(1, "CREDIT", "500", "1000", "1500");

        assertThrows(IllegalStateException.class,
                () -> processor.process(input(op, op)));
    }

    @Test
    void calculatesExactDecimalAmounts() {

        var result = processor.process(input(
                operation(1, "CREDIT", "0.10", "1000.00", "1000.10"),
                operation(2, "CREDIT", "0.20", "1000.10", "1000.30")
        ));

        assertEquals(new BigDecimal("1000.30"),
                result.statement().closingBalance());

        assertEquals(new BigDecimal("0.30"),
                result.statement().totalCredit());
    }
}