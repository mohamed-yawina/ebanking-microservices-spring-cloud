package ma.emsi.statementservice.batch;

import ma.emsi.statementservice.clients.EbankStatementClient;
import ma.emsi.statementservice.dto.StatementOperation;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StatementItemReaderTest {

    private final YearMonth month = YearMonth.of(2026, 12);

    private final EbankStatementClient client =
            mock(EbankStatementClient.class);

    private StatementOperation operation(long sequence, String account) {

        return new StatementOperation(
                sequence, account, 1L,
                UUID.randomUUID(), "CREDIT",
                BigDecimal.TEN,
                Instant.parse("2026-12-24T10:00:00Z"),
                BigDecimal.ZERO, BigDecimal.TEN
        );
    }

    @Test
    void groupsOperationsAcrossPages() {

        when(client.readPage(month, 0L))
                .thenReturn(List.of(
                        operation(1, "A"),
                        operation(2, "B")
                ));

        when(client.readPage(month, 2L))
                .thenReturn(List.of(operation(3, "A")));

        when(client.readPage(month, 3L))
                .thenReturn(List.of());

        var reader = new StatementItemReader(client, month);

        var first = reader.read();
        var second = reader.read();

        assertEquals("A", first.accountId());
        assertEquals(2, first.operations().size());

        assertEquals("B", second.accountId());
        assertEquals(1, second.operations().size());

        assertNull(reader.read());

        verify(client).readPage(month, 0L);
        verify(client).readPage(month, 2L);
        verify(client).readPage(month, 3L);
    }

    @Test
    void returnsNullWhenNoOperations() {

        when(client.readPage(month, 0L))
                .thenReturn(List.of());

        var reader = new StatementItemReader(client, month);

        assertNull(reader.read());
    }

    @Test
    void rejectsInvalidSequence() {

        when(client.readPage(month, 0L))
                .thenReturn(List.of(
                        operation(1, "A"),
                        operation(1, "B")
                ));

        var reader = new StatementItemReader(client, month);

        assertThrows(IllegalStateException.class, reader::read);
    }

    @Test
    void propagatesRemoteFailure() {

        when(client.readPage(month, 0L))
                .thenThrow(new IllegalStateException("Unavailable"));

        var reader = new StatementItemReader(client, month);

        assertThrows(IllegalStateException.class, reader::read);
    }
}