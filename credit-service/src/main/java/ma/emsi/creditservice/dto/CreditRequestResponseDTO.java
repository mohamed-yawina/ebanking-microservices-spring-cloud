package ma.emsi.creditservice.dto;

import ma.emsi.creditservice.enums.CreditStatus;
import ma.emsi.creditservice.enums.SubmissionChannel;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record CreditRequestResponseDTO(UUID id, String reference, Long customerId, BigDecimal amount,
                                       Integer durationMonths, CreditStatus status, SubmissionChannel channel,
                                       Instant submittedAt, Instant decidedAt, String advisorSubject,
                                       String decisionReason, Long version) {
}
