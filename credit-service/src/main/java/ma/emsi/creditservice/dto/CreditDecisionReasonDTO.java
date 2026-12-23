package ma.emsi.creditservice.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;

/** Decision status is fixed by the REST route; only the reason is user input. */
public record CreditDecisionReasonDTO(String decisionReason) {
    @AssertTrue(message = "Decision reason must not be blank when provided")
    @JsonIgnore
    public boolean isReasonValid() {
        return decisionReason == null || !decisionReason.isBlank();
    }

    @JsonAnySetter
    public void rejectUnexpectedField(String name, Object value) {
        throw new IllegalArgumentException("Unexpected credit decision field");
    }
}
