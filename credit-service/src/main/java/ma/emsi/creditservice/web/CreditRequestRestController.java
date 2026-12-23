package ma.emsi.creditservice.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import ma.emsi.creditservice.dto.*;
import ma.emsi.creditservice.enums.CreditStatus;
import ma.emsi.creditservice.enums.SubmissionChannel;
import ma.emsi.creditservice.exceptions.CreditValidationException;
import ma.emsi.creditservice.security.CreditContextResolver;
import ma.emsi.creditservice.services.CreditAdvisorContext;
import ma.emsi.creditservice.services.CreditCustomerContext;
import ma.emsi.creditservice.services.CreditRequestService;
import org.springframework.data.domain.PageRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.time.Instant;

@RestController
@RequestMapping("/credits")
@Tag(name = "Credits", description = "Authenticated credit requests and advisor decisions")
@SecurityRequirement(name = "bearerAuth")
public class CreditRequestRestController {
    private final CreditRequestService service;
    private final CreditContextResolver contexts;

    public CreditRequestRestController(CreditRequestService service, CreditContextResolver contexts) {
        this.service = service;
        this.contexts = contexts;
    }

    @PostMapping
    @Operation(summary = "Submit a personal credit request (CLIENT)")
    @ApiResponse(responseCode = "201", description = "Credit request created")
    @ApiResponse(responseCode = "400", description = "Invalid request")
    public ResponseEntity<CreditRequestResponseDTO> create(@Valid @RequestBody CreditRequestCreateDTO dto) {
        CreditCustomerContext customer = contexts.requireCustomer();
        if (customer.channel() != SubmissionChannel.ANGULAR) {
            throw new AccessDeniedException("Web submission context required");
        }
        var created = service.create(customer, dto);
        var location = ServletUriComponentsBuilder.fromCurrentRequestUri().pathSegment(created.reference()).build().toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping("/me")
    @Operation(summary = "List the authenticated customer's credit requests (CLIENT)")
    public CreditPageResponseDTO listOwn(@RequestParam(defaultValue = "0") @Min(0) int page,
                                        @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return CreditPageResponseDTO.from(service.listOwn(contexts.requireCustomer(), PageRequest.of(page, size)));
    }

    @GetMapping("/{reference}")
    @Operation(summary = "Get a credit request (owner CLIENT or ADVISOR)")
    @ApiResponse(responseCode = "404", description = "Credit request not found or unavailable to the caller")
    public CreditRequestResponseDTO get(@PathVariable String reference) {
        var actor = contexts.resolve();
        if (actor instanceof CreditCustomerContext customer) {
            return service.getOwnByReference(customer, reference);
        }
        if (actor instanceof CreditAdvisorContext advisor) {
            return service.getByReference(advisor, reference);
        }
        throw new AccessDeniedException("Verified credit identity required");
    }

    @GetMapping
    @Operation(summary = "List credit requests (ADVISOR)", description = "Optional status, channel and submission period [from, to). Page numbering starts at zero; size is 1–100.")
    public CreditPageResponseDTO list(@RequestParam(required = false) CreditStatus status,
                                     @RequestParam(required = false) SubmissionChannel channel,
                                     @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
                                     @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
                                     @RequestParam(defaultValue = "0") @Min(0) int page,
                                     @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return CreditPageResponseDTO.from(service.listForAdvisor(contexts.requireAdvisor(), null, status, channel,
                from, to, PageRequest.of(page, size)));
    }

    @PatchMapping("/{reference}/accept")
    @Operation(summary = "Accept a pending credit request (ADVISOR)")
    @ApiResponse(responseCode = "409", description = "Already decided or concurrent decision")
    public CreditRequestResponseDTO accept(@PathVariable String reference,
                                           @Valid @RequestBody(required = false) CreditDecisionReasonDTO body) {
        return service.decideByReference(contexts.requireAdvisor(), reference,
                new CreditDecisionDTO(CreditStatus.ACCEPTED, body == null ? null : body.decisionReason()));
    }

    @PatchMapping("/{reference}/refuse")
    @Operation(summary = "Refuse a pending credit request with a reason (ADVISOR)")
    @ApiResponse(responseCode = "400", description = "Missing or invalid refusal reason")
    @ApiResponse(responseCode = "409", description = "Already decided or concurrent decision")
    public CreditRequestResponseDTO refuse(@PathVariable String reference, @Valid @RequestBody CreditDecisionReasonDTO body) {
        var advisor = contexts.requireAdvisor();
        if (body.decisionReason() == null) {
            throw new CreditValidationException("Refusal reason required");
        }
        return service.decideByReference(advisor, reference, new CreditDecisionDTO(CreditStatus.REFUSED, body.decisionReason()));
    }
}
