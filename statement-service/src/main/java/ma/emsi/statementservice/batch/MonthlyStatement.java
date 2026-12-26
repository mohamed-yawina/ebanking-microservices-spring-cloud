package ma.emsi.statementservice.batch;

import java.math.BigDecimal;
import java.time.YearMonth;

public record MonthlyStatement(
        String accountId,
        Long customerId,
        YearMonth month,
        BigDecimal openingBalance,
        BigDecimal closingBalance,
        BigDecimal totalDebit,
        BigDecimal totalCredit,
        long operationCount
) {
}