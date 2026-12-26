package ma.emsi.statementservice.batch;

import ma.emsi.statementservice.clients.EbankStatementClient;
import ma.emsi.statementservice.dto.StatementOperation;
import org.springframework.batch.infrastructure.item.ItemReader;

import java.time.YearMonth;
import java.util.*;

public class StatementItemReader
        implements ItemReader<AccountOperations> {

    private final EbankStatementClient client;
    private final YearMonth month;

    private Iterator<AccountOperations> iterator;

    public StatementItemReader(
            EbankStatementClient client,
            YearMonth month) {

        this.client = Objects.requireNonNull(client);
        this.month = Objects.requireNonNull(month);
    }

    @Override
    public AccountOperations read() {

        if (iterator == null) {
            iterator = loadOperations().iterator();
        }

        return iterator.hasNext() ? iterator.next() : null;
    }

    private List<AccountOperations> loadOperations() {

        Map<String, List<StatementOperation>> grouped =
                new LinkedHashMap<>();

        long cursor = 0;
        int pages = 0;

        while (true) {

            if (++pages > 2000) {
                throw new IllegalStateException(
                        "Statement pagination limit exceeded");
            }

            List<StatementOperation> page =
                    client.readPage(month, cursor);

            if (page.isEmpty()) {
                break;
            }

            for (StatementOperation operation : page) {

                if (operation.ledgerSequence() <= cursor
                        || operation.accountId() == null
                        || operation.accountId().isBlank()
                        || operation.customerId() == null
                        || operation.customerId() <= 0) {

                    throw new IllegalStateException(
                            "Invalid statement operation");
                }

                grouped.computeIfAbsent(
                        operation.accountId(),
                        key -> new ArrayList<>()
                ).add(operation);

                cursor = operation.ledgerSequence();
            }
        }

        List<AccountOperations> result = new ArrayList<>();

        grouped.forEach((accountId, operations) ->
                result.add(new AccountOperations(
                        accountId,
                        operations.get(0).customerId(),
                        month,
                        operations
                )));

        return result;
    }
}