package ma.emsi.statementservice.batch;

import ma.emsi.statementservice.dto.StatementOperation;
import org.springframework.batch.infrastructure.item.Chunk;
import org.springframework.batch.infrastructure.item.ItemWriter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

public class StatementItemWriter
        implements ItemWriter<GeneratedStatement> {

    private final JdbcTemplate jdbc;

    public StatementItemWriter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional
    public void write(Chunk<? extends GeneratedStatement> chunk) {

        for (GeneratedStatement generated : chunk) {

            MonthlyStatement s = generated.statement();

            UUID statementId = jdbc.queryForObject("""
                INSERT INTO bank_statements (
                    id, account_id, customer_id,
                    statement_month, opening_balance,
                    closing_balance, total_debit,
                    total_credit, operation_count
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (account_id, statement_month)
                DO UPDATE SET
                    opening_balance = EXCLUDED.opening_balance,
                    closing_balance = EXCLUDED.closing_balance,
                    total_debit = EXCLUDED.total_debit,
                    total_credit = EXCLUDED.total_credit,
                    operation_count = EXCLUDED.operation_count,
                    generated_at = CURRENT_TIMESTAMP
                WHERE bank_statements.customer_id =
                    EXCLUDED.customer_id
                RETURNING id
                """,
                UUID.class,
                UUID.randomUUID(),
                s.accountId(),
                s.customerId(),
                s.month().atDay(1),
                s.openingBalance(),
                s.closingBalance(),
                s.totalDebit(),
                s.totalCredit(),
                s.operationCount()
            );

            if (statementId == null) {
                throw new IllegalStateException(
                        "Statement persistence failed");
            }

            jdbc.update("""
                DELETE FROM statement_operations
                WHERE statement_id = ?
                """, statementId);

            for (StatementOperation op : generated.operations()) {

                jdbc.update("""
                    INSERT INTO statement_operations (
                        statement_id, operation_id,
                        ledger_sequence, direction,
                        amount, booked_at,
                        previous_balance, resulting_balance
                    )
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    statementId,
                    op.operationId(),
                    op.ledgerSequence(),
                    op.direction(),
                    op.amount(),
                    OffsetDateTime.ofInstant(
                            op.bookedAt(), ZoneOffset.UTC),
                    op.previousBalance(),
                    op.resultingBalance()
                );
            }
        }
    }
}