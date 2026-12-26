package ma.emsi.ebankservice.ledger;

import ma.emsi.ebankservice.entities.BankAccount;
import ma.emsi.ebankservice.repositories.BankAccountRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.util.StringUtils;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Path;
import java.util.*;

@Component
class AccountImport implements ApplicationRunner {
    private final Path source;
    private final boolean requireAccounts;
    private final BankAccountRepository accounts;
    private final org.springframework.jdbc.core.JdbcTemplate db;
    private final AccountOwnership ownership;

    AccountImport(@Value("${bank.snapshot:}") String source,
                  @Value("${bank.require-accounts:false}") boolean requireAccounts,
                  BankAccountRepository accounts,
                  org.springframework.jdbc.core.JdbcTemplate db,
                  AccountOwnership ownership) {
        this.requireAccounts = requireAccounts;
        this.source = StringUtils.hasText(source) ? Path.of(source) : null;
        this.accounts = accounts;
        this.db = db;
        this.ownership = ownership;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (source == null) {
            if (requireAccounts && accounts.count() == 0) throw new IllegalStateException("Missing account snapshot");
            return;
        }
        if (accounts.count() != 0
                || db.queryForObject("select count(*) from ledger", Long.class) != 0
                || db.queryForObject("select count(*) from account_ownership", Long.class) != 0) {
            throw new IllegalStateException("Import requires an empty database");
        }
        var rows = JsonMapper.builder().build().readValue(source.toFile(), BankAccount[].class);
        Set<String> ids = new HashSet<>();
        for (BankAccount row : rows) {
            if (!StringUtils.hasText(row.getId()) || !ids.add(row.getId()) || row.getBalance() == null
                    || row.getBalance().scale() > 30 || row.getBalance().precision() - row.getBalance().scale() > 30)
                throw new IllegalArgumentException("Invalid snapshot");
        }
        if (ids.isEmpty()) throw new IllegalArgumentException("Empty snapshot");
        for (BankAccount row : rows) {
            ownership.register(row.getId(), row.getCustomerId());
        }

        accounts.saveAllAndFlush(Arrays.asList(rows));
    }
}
