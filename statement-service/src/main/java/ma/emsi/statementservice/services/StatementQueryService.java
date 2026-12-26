package ma.emsi.statementservice.services;

import ma.emsi.statementservice.dto.StatementSummary;
import ma.emsi.statementservice.dto.StatementDetails;
import ma.emsi.statementservice.repositories.StatementRepository;
import ma.emsi.statementservice.security.StatementCustomerContext;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@Service
public class StatementQueryService {

    private final StatementRepository repository;
    private final StatementCustomerContext customerContext;

    public StatementQueryService(
            StatementRepository repository,
            StatementCustomerContext customerContext) {

        this.repository = repository;
        this.customerContext = customerContext;
    }

    @Transactional(readOnly = true)
    public List<StatementSummary> getMyStatements() {

        Long customerId = customerContext.requireCustomerId();

        return repository.findByCustomerId(customerId);
    }

    @Transactional(
            readOnly = true,
            isolation = Isolation.REPEATABLE_READ
    )
    public StatementDetails getMyStatement(UUID id) {

        Long customerId = customerContext.requireCustomerId();

        StatementSummary statement = repository
                .findByIdAndCustomerId(id, customerId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Statement not found"
                ));

        var operations = repository.findOperations(id, customerId);

        if (operations.size() != statement.operationCount()) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Inconsistent statement data"
            );
        }

        return new StatementDetails(statement, operations);
    }
}