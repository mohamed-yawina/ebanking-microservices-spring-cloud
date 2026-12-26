package ma.emsi.ebankservice.ledger;

import lombok.RequiredArgsConstructor;
import ma.emsi.ebankservice.entities.BankAccount;
import ma.emsi.ebankservice.repositories.BankAccountRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

import static org.springframework.http.HttpStatus.*;

@Service
@Transactional
@RequiredArgsConstructor
public class Ledger {
    private final BankAccountRepository accounts;
    private final JdbcTemplate db;
    private final AccountOwnership ownership;

    public enum Direction { DEBIT, CREDIT }
    public record Request(UUID operationId, Direction direction, BigDecimal amount) {}
    public record Entry(long seq, String account, UUID operationId, Direction direction,
                        BigDecimal amount, Instant bookedAt, BigDecimal previousBalance, BigDecimal resultingBalance) {}

    static final RowMapper<Entry> ROW = (rs, n) -> new Entry(rs.getLong("seq"), rs.getString("account"),
            rs.getObject("operation_id", UUID.class), Direction.valueOf(rs.getString("direction")),
            rs.getBigDecimal("amount"), rs.getTimestamp("booked_at").toInstant(),
            rs.getBigDecimal("previous_balance"), rs.getBigDecimal("resulting_balance"));

    private BankAccount lock(String id) {
        return accounts.lockById(id).orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
    }

    private void validateBalance(BigDecimal balance) {
        if (balance == null || balance.signum() < 0 || balance.scale() > 30 || balance.compareTo(BigDecimal.TEN.pow(30)) >= 0)
            throw new ResponseStatusException(BAD_REQUEST);
    }

    public List<BankAccount> accounts() {
        return accounts.findAll();
    }

    public BankAccount open(BankAccount account) {
        validateBalance(account.getBalance());
        if (account.getBalance().stripTrailingZeros().scale() > 2) throw new ResponseStatusException(BAD_REQUEST);
        if (account.getId() == null || account.getId().isBlank()) {
            throw new ResponseStatusException(BAD_REQUEST);
        }

        Long previousOperations = db.queryForObject(
                "select count(*) from ledger where account = ?",
                Long.class, account.getId());

        Long previousOwners = db.queryForObject(
                "select count(*) from account_ownership where account_id = ?",
                Long.class, account.getId());

        if (accounts.existsById(account.getId())
                || previousOperations == null || previousOperations != 0
                || previousOwners == null || previousOwners != 0) {
            throw new ResponseStatusException(
                    CONFLICT, "Account identifier already used");
        }

        ownership.register(account.getId(), account.getCustomerId());
        return accounts.save(account);
    }

    public BankAccount update(String id, BankAccount input) {
        BankAccount account = lock(id);
        if (!Objects.equals(account.getCustomerId(), input.getCustomerId())) {
            throw new ResponseStatusException(CONFLICT, "Account ownership cannot be changed");
        }
        ownership.ensureOwner(id, account.getCustomerId());
        validateBalance(input.getBalance());
        BigDecimal delta = input.getBalance().subtract(account.getBalance());
        if (delta.signum() != 0) {
            append(account, new Request(UUID.randomUUID(), delta.signum() > 0 ? Direction.CREDIT : Direction.DEBIT, delta.abs()));
        }
        account.setType(input.getType());

        return account;
    }

    public void close(String id) {
        BankAccount account = lock(id);
        ownership.ensureOwner(id, account.getCustomerId());
        accounts.delete(account);
    }

    public Entry post(String id, Request request) {
        if (request.operationId() == null || request.direction() == null || request.amount() == null
                || request.amount().signum() <= 0 || request.amount().stripTrailingZeros().scale() > 2)
            throw new ResponseStatusException(BAD_REQUEST);
        BankAccount account = lock(id);
        ownership.ensureOwner(id, account.getCustomerId());
        var existing = db.query("select * from ledger where account=? and operation_id=?", ROW, id, request.operationId());
        if (existing.isEmpty()) return append(account, request);
        Entry entry = existing.get(0);
        if (entry.direction() != request.direction() || entry.amount().compareTo(request.amount()) != 0)
            throw new ResponseStatusException(CONFLICT);
        return entry;
    }

    private Entry append(BankAccount account, Request request) {
        BigDecimal before = account.getBalance();
        BigDecimal after = request.direction() == Direction.CREDIT
                ? before.add(request.amount()) : before.subtract(request.amount());
        if (after.signum() < 0) throw new ResponseStatusException(CONFLICT);
        validateBalance(after);
        db.update("""
                insert into ledger(account, operation_id, direction, amount, booked_at, previous_balance, resulting_balance)
                values(?,?,?,?,?,?,?)
                """, account.getId(), request.operationId(), request.direction().name(), request.amount(),
                Instant.now(), before, after);
        account.setBalance(after);
        return db.queryForObject("select * from ledger where account=? and operation_id=?", ROW,
                account.getId(), request.operationId());
    }

    public List<Entry> history(String id, long after) {
        return db.query("select * from ledger where account=? and seq>? order by seq limit 100", ROW, id, after);
    }
}
