package ma.emsi.statementservice.batch;

import ma.emsi.statementservice.dto.StatementOperation;
import java.time.YearMonth;
import java.util.List;

public record AccountOperations(
        String accountId,
        Long customerId,
        YearMonth month,
        List<StatementOperation> operations
) {
    public AccountOperations {
        operations = List.copyOf(operations);
    }
}