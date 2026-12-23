package ma.emsi.creditservice.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

public record CreditRequestCreateDTO(
        @NotNull @Positive BigDecimal amount,
        @NotNull @Positive Integer durationMonths) {

    @JsonAnySetter
    public void rejectUnexpectedField(String name, Object value) {
        throw new IllegalArgumentException("Unexpected credit creation field");
    }
}
