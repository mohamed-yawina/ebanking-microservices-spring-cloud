package ma.emsi.statementservice.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record StatementOperationResponse(
        UUID operationId,
        long ledgerSequence,
        String direction,
        BigDecimal amount,
        Instant bookedAt,
        BigDecimal previousBalance,
        BigDecimal resultingBalance
) {}