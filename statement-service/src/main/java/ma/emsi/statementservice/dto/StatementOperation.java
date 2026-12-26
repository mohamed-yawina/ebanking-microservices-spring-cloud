package ma.emsi.statementservice.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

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