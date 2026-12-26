package ma.emsi.statementservice.dto;

import java.util.List;

public record StatementDetails(
        StatementSummary statement,
        List<StatementOperationResponse> operations
) {
    public StatementDetails {
        operations = List.copyOf(operations);
    }
}