package ma.emsi.creditservice.services;

import jakarta.validation.Validator;
import ma.emsi.creditservice.dto.CreditDecisionDTO;
import ma.emsi.creditservice.dto.CreditRequestCreateDTO;
import ma.emsi.creditservice.dto.CreditRequestResponseDTO;
import ma.emsi.creditservice.entities.CreditRequest;
import ma.emsi.creditservice.enums.CreditStatus;
import ma.emsi.creditservice.enums.SubmissionChannel;
import ma.emsi.creditservice.exceptions.CreditConflictException;
import ma.emsi.creditservice.exceptions.CreditNotFoundException;
import ma.emsi.creditservice.exceptions.CreditValidationException;
import ma.emsi.creditservice.mappers.CreditRequestMapper;
import ma.emsi.creditservice.repositories.CreditRequestRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.SQLException;
import java.time.Instant;
import java.util.UUID;

/** Internal business API. Callers must supply contexts derived from verified server-side identities. */
@Service
@Transactional(readOnly = true)
public class CreditRequestService {
    private final CreditRequestRepository repository;
    private final CreditRequestMapper mapper;
    private final Validator validator;

    public CreditRequestService(CreditRequestRepository repository, CreditRequestMapper mapper, Validator validator) {
        this.repository = repository;
        this.mapper = mapper;
        this.validator = validator;
    }

    @Transactional
    public CreditRequestResponseDTO create(CreditCustomerContext customer, CreditRequestCreateDTO dto) {
        requireContext(customer);
        validate(dto);
        var request = mapper.toEntity(dto, "CR-" + UUID.randomUUID(), customer.customerId(), customer.channel(), Instant.now());
        try {
            return mapper.toResponse(repository.saveAndFlush(request));
        } catch (DataIntegrityViolationException exception) {
            // The unique database constraint is authoritative, including simultaneous inserts.
            Throwable cause = exception.getMostSpecificCause();
            if (cause instanceof SQLException sql && "23505".equals(sql.getSQLState())) {
                throw new CreditConflictException("Credit reference conflict; submit again", exception);
            }
            throw exception;
        }
    }

    public CreditRequestResponseDTO getOwnById(CreditCustomerContext customer, UUID id) {
        requireContext(customer);
        return repository.findByIdAndCustomerId(id, customer.customerId())
                .map(mapper::toResponse).orElseThrow(CreditNotFoundException::new);
    }

    @Transactional(readOnly = true, noRollbackFor = CreditNotFoundException.class)
    public CreditRequestResponseDTO getOwnByReference(CreditCustomerContext customer, String reference) {
        requireContext(customer);
        return repository.findByReferenceAndCustomerId(reference, customer.customerId())
                .map(mapper::toResponse).orElseThrow(CreditNotFoundException::new);
    }

    public Page<CreditRequestResponseDTO> listOwn(CreditCustomerContext customer, Pageable pageable) {
        requireContext(customer);
        return repository.findByCustomerId(customer.customerId(), orderedPage(pageable)).map(mapper::toResponse);
    }

    public CreditRequestResponseDTO getByReference(CreditAdvisorContext advisor, String reference) {
        requireContext(advisor);
        return repository.findByReference(reference).map(mapper::toResponse).orElseThrow(CreditNotFoundException::new);
    }

    /** Optional filters compose together; the period is [from, to). */
    public Page<CreditRequestResponseDTO> listForAdvisor(CreditAdvisorContext advisor, Long customerId,
                                                        CreditStatus status, Instant from, Instant to, Pageable pageable) {
        return listForAdvisor(advisor, customerId, status, null, from, to, pageable);
    }

    public Page<CreditRequestResponseDTO> listForAdvisor(CreditAdvisorContext advisor, Long customerId,
                                                        CreditStatus status, SubmissionChannel channel,
                                                        Instant from, Instant to, Pageable pageable) {
        requireContext(advisor);
        if ((customerId != null && customerId <= 0) || (from != null && to != null && !from.isBefore(to))) {
            throw new CreditValidationException("Invalid credit filters");
        }
        Specification<CreditRequest> filter = Specification.unrestricted();
        if (customerId != null) {
            filter = filter.and((root, query, cb) -> cb.equal(root.get("customerId"), customerId));
        }
        if (status != null) {
            filter = filter.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        if (channel != null) {
            filter = filter.and((root, query, cb) -> cb.equal(root.get("channel"), channel));
        }
        if (from != null) {
            filter = filter.and((root, query, cb) -> cb.greaterThanOrEqualTo(root.get("submittedAt"), from));
        }
        if (to != null) {
            filter = filter.and((root, query, cb) -> cb.lessThan(root.get("submittedAt"), to));
        }
        return repository.findAll(filter, orderedPage(pageable)).map(mapper::toResponse);
    }

    @Transactional
    public CreditRequestResponseDTO decide(CreditAdvisorContext advisor, UUID id, CreditDecisionDTO dto) {
        requireContext(advisor);
        validate(dto);
        CreditRequest request = repository.findById(id).orElseThrow(CreditNotFoundException::new);
        return recordDecision(advisor, request, dto);
    }

    @Transactional
    public CreditRequestResponseDTO decideByReference(CreditAdvisorContext advisor, String reference, CreditDecisionDTO dto) {
        requireContext(advisor);
        validate(dto);
        CreditRequest request = repository.findByReference(reference).orElseThrow(CreditNotFoundException::new);
        return recordDecision(advisor, request, dto);
    }

    private CreditRequestResponseDTO recordDecision(CreditAdvisorContext advisor, CreditRequest request, CreditDecisionDTO dto) {
        if (request.getStatus() != CreditStatus.PENDING) {
            throw new CreditConflictException("Credit request already decided");
        }
        Instant decidedAt = Instant.now();
        if (decidedAt.isBefore(request.getSubmittedAt())) {
            throw new CreditValidationException("Decision time precedes submission");
        }
        request.recordDecision(dto.status(), decidedAt, advisor.subject(), dto.decisionReason());
        try {
            // Flush inside the transaction so a version conflict becomes an explicit business conflict.
            return mapper.toResponse(repository.saveAndFlush(request));
        } catch (OptimisticLockingFailureException exception) {
            throw new CreditConflictException("Credit request modified by a concurrent decision", exception);
        }
    }

    private void validate(Object dto) {
        if (dto == null || !validator.validate(dto).isEmpty()) {
            throw new CreditValidationException("Invalid credit request data");
        }
    }

    private static void requireContext(Object context) {
        if (context == null) {
            throw new CreditValidationException("Verified credit identity required");
        }
    }

    private static Pageable orderedPage(Pageable pageable) {
        if (pageable == null || pageable.isUnpaged()) {
            throw new CreditValidationException("Pagination required");
        }
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Direction.DESC, "submittedAt", "id"));
    }
}
