package ma.emsi.creditservice.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import ma.emsi.creditservice.enums.CreditStatus;

public record CreditDecisionDTO(@NotNull CreditStatus status, String decisionReason) {
    @AssertTrue(message = "A decision must be ACCEPTED or REFUSED; a refusal requires a reason")
    @JsonIgnore
    public boolean isDecisionValid() {
        return (status == CreditStatus.ACCEPTED || status == CreditStatus.REFUSED)
                && (decisionReason == null || !decisionReason.isBlank())
                && (status != CreditStatus.REFUSED || decisionReason != null);
    }

    @JsonAnySetter
    public void rejectUnexpectedField(String name, Object value) {
        throw new IllegalArgumentException("Unexpected credit decision field");
    }
}
