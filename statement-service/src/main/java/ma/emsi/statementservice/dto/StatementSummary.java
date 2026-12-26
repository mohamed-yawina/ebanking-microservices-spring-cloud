package ma.emsi.statementservice.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record StatementSummary(
        UUID id,
        String accountId,
        LocalDate statementMonth,
        BigDecimal openingBalance,
        BigDecimal closingBalance,
        BigDecimal totalDebit,
        BigDecimal totalCredit,
        long operationCount,
        Instant generatedAt
) {}