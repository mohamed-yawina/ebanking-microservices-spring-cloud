package ma.emsi.statementservice.batch;

import ma.emsi.statementservice.dto.StatementOperation;
import java.util.List;

public record GeneratedStatement(
        MonthlyStatement statement,
        List<StatementOperation> operations
) {
    public GeneratedStatement {
        operations = List.copyOf(operations);
    }
}