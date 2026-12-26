package ma.emsi.statementservice.repositories;

import ma.emsi.statementservice.dto.StatementSummary;
import ma.emsi.statementservice.dto.StatementOperationResponse;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class StatementRepository {

    private final JdbcTemplate jdbc;

    public StatementRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static final RowMapper<StatementSummary> SUMMARY_MAPPER =
            (rs, rowNum) -> new StatementSummary(
                    rs.getObject("id", UUID.class),
                    rs.getString("account_id"),
                    rs.getObject("statement_month", LocalDate.class),
                    rs.getBigDecimal("opening_balance"),
                    rs.getBigDecimal("closing_balance"),
                    rs.getBigDecimal("total_debit"),
                    rs.getBigDecimal("total_credit"),
                    rs.getLong("operation_count"),
                    rs.getObject("generated_at", OffsetDateTime.class)
                            .toInstant()
            );

    private static final RowMapper<StatementOperationResponse> OPERATION_MAPPER =
            (rs, rowNum) -> new StatementOperationResponse(
                    rs.getObject("operation_id", UUID.class),
                    rs.getLong("ledger_sequence"),
                    rs.getString("direction"),
                    rs.getBigDecimal("amount"),
                    rs.getObject("booked_at", OffsetDateTime.class)
                            .toInstant(),
                    rs.getBigDecimal("previous_balance"),
                    rs.getBigDecimal("resulting_balance")
            );

    public List<StatementSummary> findByCustomerId(Long customerId) {

        return jdbc.query("""
                SELECT id, account_id, statement_month,
                       opening_balance, closing_balance,
                       total_debit, total_credit,
                       operation_count, generated_at
                FROM bank_statements
                WHERE customer_id = ?
                ORDER BY statement_month DESC, account_id ASC
                """, SUMMARY_MAPPER, customerId);
    }

    public Optional<StatementSummary> findByIdAndCustomerId(
            UUID id, Long customerId) {

        return jdbc.query("""
                SELECT id, account_id, statement_month,
                       opening_balance, closing_balance,
                       total_debit, total_credit,
                       operation_count, generated_at
                FROM bank_statements
                WHERE id = ? AND customer_id = ?
                """, SUMMARY_MAPPER, id, customerId)
                .stream()
                .findFirst();
    }

    public List<StatementOperationResponse> findOperations(
            UUID statementId, Long customerId) {

        return jdbc.query("""
                SELECT o.operation_id, o.ledger_sequence,
                       o.direction, o.amount, o.booked_at,
                       o.previous_balance, o.resulting_balance
                FROM statement_operations o
                INNER JOIN bank_statements s
                    ON s.id = o.statement_id
                WHERE s.id = ? AND s.customer_id = ?
                ORDER BY o.ledger_sequence ASC
                """, OPERATION_MAPPER, statementId, customerId);
    }
}