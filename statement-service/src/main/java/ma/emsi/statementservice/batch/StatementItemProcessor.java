package ma.emsi.statementservice.batch;

import ma.emsi.statementservice.dto.StatementOperation;
import org.springframework.batch.infrastructure.item.ItemProcessor;

import java.math.BigDecimal;
import java.time.ZoneOffset;
import java.time.YearMonth;
import java.util.*;

public class StatementItemProcessor
        implements ItemProcessor<AccountOperations, GeneratedStatement> {

    @Override
    public GeneratedStatement process(AccountOperations input) {

        if (input.operations().isEmpty()) {
            throw new IllegalStateException("Empty account operations");
        }

        List<StatementOperation> operations =
                new ArrayList<>(input.operations());

        operations.sort(
                Comparator.comparingLong(
                        StatementOperation::ledgerSequence));

        BigDecimal opening = operations.get(0).previousBalance();
        BigDecimal balance = opening;
        BigDecimal debit = BigDecimal.ZERO;
        BigDecimal credit = BigDecimal.ZERO;

        Set<UUID> operationIds = new HashSet<>();
        long previousSequence = 0;

        for (StatementOperation operation : operations) {

            if (!Objects.equals(input.accountId(), operation.accountId())
                    || !Objects.equals(input.customerId(), operation.customerId())
                    || operation.operationId() == null
                    || !operationIds.add(operation.operationId())
                    || operation.ledgerSequence() <= previousSequence
                    || operation.bookedAt() == null
                    || !input.month().equals(YearMonth.from(
                            operation.bookedAt().atZone(ZoneOffset.UTC)))
                    || operation.amount() == null
                    || operation.amount().signum() <= 0
                    || operation.previousBalance() == null
                    || operation.resultingBalance() == null
                    || operation.previousBalance().signum() < 0
                    || operation.resultingBalance().signum() < 0
                    || balance == null
                    || balance.compareTo(operation.previousBalance()) != 0) {

                throw new IllegalStateException(
                        "Inconsistent statement operation");
            }

            BigDecimal expected;

            if ("CREDIT".equals(operation.direction())) {

                credit = credit.add(operation.amount());
                expected = balance.add(operation.amount());

            } else if ("DEBIT".equals(operation.direction())) {

                debit = debit.add(operation.amount());
                expected = balance.subtract(operation.amount());

            } else {
                throw new IllegalStateException("Invalid direction");
            }

            if (expected.compareTo(operation.resultingBalance()) != 0) {
                throw new IllegalStateException("Invalid operation balance");
            }

            balance = expected;
            previousSequence = operation.ledgerSequence();
        }

        MonthlyStatement statement = new MonthlyStatement(
                input.accountId(),
                input.customerId(),
                input.month(),
                opening,
                balance,
                debit,
                credit,
                operations.size()
        );

        return new GeneratedStatement(statement, operations);
    }
}