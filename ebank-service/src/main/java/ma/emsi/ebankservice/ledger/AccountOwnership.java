package ma.emsi.ebankservice.ledger;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.Objects;

import static org.springframework.http.HttpStatus.*;

@Service
@RequiredArgsConstructor
public class AccountOwnership {

    private final JdbcTemplate db;

    public void register(String accountId, Long customerId) {

        if (accountId == null || accountId.isBlank()
                || customerId == null || customerId <= 0) {
            throw new ResponseStatusException(BAD_REQUEST);
        }

        db.update("""
                insert into account_ownership(account_id, customer_id)
                values (?, ?)
                """, accountId, customerId);
    }

    public void ensureOwner(String accountId, Long customerId) {

        if (customerId == null || customerId <= 0) {
            throw new ResponseStatusException(BAD_REQUEST);
        }

        var owners = db.queryForList("""
                select customer_id
                from account_ownership
                where account_id = ?
                """, Long.class, accountId);

        if (owners.isEmpty()) {

            Long operations = db.queryForObject(
                    "select count(*) from ledger where account = ?",
                    Long.class, accountId);

            if (operations == null || operations != 0) {
                throw new ResponseStatusException(
                        CONFLICT, "Historical ownership requires verification");
            }

            register(accountId, customerId);
            return;
        }

        if (!Objects.equals(owners.get(0), customerId)) {
            throw new ResponseStatusException(
                    CONFLICT, "Account ownership cannot be changed");
        }
    }
}
