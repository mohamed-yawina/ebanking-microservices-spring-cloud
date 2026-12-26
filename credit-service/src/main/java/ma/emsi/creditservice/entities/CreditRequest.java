package ma.emsi.creditservice.entities;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import ma.emsi.creditservice.enums.CreditStatus;
import ma.emsi.creditservice.enums.SubmissionChannel;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "credit_requests")
public class CreditRequest {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @NotBlank
    @Size(max = 128)
    @Column(nullable = false, unique = true, length = 128, updatable = false)
    private String reference;

    @NotNull
    @Positive
    @Column(name = "customer_id", nullable = false, updatable = false)
    private Long customerId;

    @NotNull
    @Positive
    @Column(nullable = false, columnDefinition = "numeric", updatable = false)
    private BigDecimal amount;

    @NotNull
    @Positive
    @Column(name = "duration_months", nullable = false, updatable = false)
    private Integer durationMonths;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private CreditStatus status = CreditStatus.PENDING;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16, updatable = false)
    private SubmissionChannel channel;

    @NotNull
    @Column(name = "submitted_at", nullable = false, updatable = false)
    private Instant submittedAt;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Size(max = 255)
    @Column(name = "advisor_subject", length = 255)
    private String advisorSubject;

    @Column(name = "decision_reason", columnDefinition = "text")
    private String decisionReason;

    @Version
    @Column(nullable = false)
    private Long version;

    protected CreditRequest() {
    }

    public CreditRequest(String reference, Long customerId, BigDecimal amount, Integer durationMonths,
                         SubmissionChannel channel, Instant submittedAt) {
        this.reference = reference;
        this.customerId = customerId;
        this.amount = amount;
        this.durationMonths = durationMonths;
        this.channel = channel;
        this.submittedAt = submittedAt;
    }

    // Set decision metadata together so a partially recorded decision is never persisted.
    public void recordDecision(CreditStatus decision, Instant decidedAt, String advisorSubject, String reason) {
        if (status != CreditStatus.PENDING || decision == null || decision == CreditStatus.PENDING
                || submittedAt == null || decidedAt == null || decidedAt.isBefore(submittedAt)
                || advisorSubject == null || advisorSubject.isBlank() || advisorSubject.length() > 255
                || (reason != null && reason.isBlank()) || (decision == CreditStatus.REFUSED && reason == null)) {
            throw new IllegalArgumentException("Invalid credit decision");
        }
        this.status = decision;
        this.decidedAt = decidedAt;
        this.advisorSubject = advisorSubject;
        this.decisionReason = reason;
    }

    @AssertTrue(message = "Decision metadata must match the credit status")
    public boolean isDecisionConsistent() {
        if (status == CreditStatus.PENDING) {
            return decidedAt == null && advisorSubject == null && decisionReason == null;
        }
        return status != null && submittedAt != null && decidedAt != null && !decidedAt.isBefore(submittedAt)
                && advisorSubject != null && !advisorSubject.isBlank()
                && (decisionReason == null || !decisionReason.isBlank())
                && (status != CreditStatus.REFUSED || decisionReason != null);
    }

    public UUID getId() { return id; }
    public String getReference() { return reference; }
    public Long getCustomerId() { return customerId; }
    public BigDecimal getAmount() { return amount; }
    public Integer getDurationMonths() { return durationMonths; }
    public CreditStatus getStatus() { return status; }
    public SubmissionChannel getChannel() { return channel; }
    public Instant getSubmittedAt() { return submittedAt; }
    public Instant getDecidedAt() { return decidedAt; }
    public String getAdvisorSubject() { return advisorSubject; }
    public String getDecisionReason() { return decisionReason; }
    public Long getVersion() { return version; }
}
