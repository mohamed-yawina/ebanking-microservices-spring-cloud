package ma.emsi.creditservice;

import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import ma.emsi.creditservice.dto.CreditDecisionDTO;
import ma.emsi.creditservice.dto.CreditRequestCreateDTO;
import ma.emsi.creditservice.entities.CreditRequest;
import ma.emsi.creditservice.enums.CreditStatus;
import ma.emsi.creditservice.enums.SubmissionChannel;
import ma.emsi.creditservice.mappers.CreditRequestMapper;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class CreditModelTest {
    private static final Instant SUBMITTED = Instant.parse("2026-01-01T10:00:00Z");
    private final CreditRequestMapper mapper = new CreditRequestMapper();

    @Test
    void createInputValidatesPositiveAmountAndDurationWithoutBusinessCeiling() {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            assertTrue(validator.validate(new CreditRequestCreateDTO(new BigDecimal("123456789012345678901234567890.1234"), 12)).isEmpty());
            assertEquals(2, validator.validate(new CreditRequestCreateDTO(BigDecimal.ZERO, 0)).size());
            assertEquals(2, validator.validate(new CreditRequestCreateDTO(null, null)).size());
            assertEquals(2, validator.validate(new CreditRequestCreateDTO(new BigDecimal("-1"), -1)).size());
        }
    }

    @Test
    void rejectsIdentityAndStateInCreationJson() {
        var json = JsonMapper.builder().build();
        assertEquals(12, json.readValue("{\"amount\":100,\"durationMonths\":12}", CreditRequestCreateDTO.class).durationMonths());
        for (String field : new String[]{"customerId", "channel", "status", "advisorSubject", "id", "reference", "decidedAt"}) {
            assertThrows(Exception.class, () -> json.readValue("{\"amount\":100,\"durationMonths\":12,\"" + field + "\":null}", CreditRequestCreateDTO.class), field);
        }
        assertThrows(Exception.class, () -> json.readValue("{\"status\":\"ACCEPTED\",\"advisorSubject\":\"fake\"}", CreditDecisionDTO.class));
    }

    @Test
    void decisionValidationRequiresTerminalStatusAndRefusalReason() {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            assertTrue(validator.validate(new CreditDecisionDTO(CreditStatus.ACCEPTED, null)).isEmpty());
            assertTrue(validator.validate(new CreditDecisionDTO(CreditStatus.REFUSED, "Reason")).isEmpty());
            assertFalse(validator.validate(new CreditDecisionDTO(CreditStatus.REFUSED, null)).isEmpty());
            assertFalse(validator.validate(new CreditDecisionDTO(CreditStatus.REFUSED, " \t")).isEmpty());
            assertFalse(validator.validate(new CreditDecisionDTO(CreditStatus.PENDING, "Reason")).isEmpty());
            assertFalse(validator.validate(new CreditDecisionDTO(null, null)).isEmpty());
        }
    }

    @Test
    void mapperKeepsTrustedMetadataAndPendingState() {
        var entity = newRequest();
        var response = mapper.toResponse(entity);
        assertEquals(42L, response.customerId());
        assertEquals("CREDIT-TEST", response.reference());
        assertEquals(new BigDecimal("123.456"), response.amount());
        assertEquals(12, response.durationMonths());
        assertEquals(CreditStatus.PENDING, response.status());
        assertEquals(SubmissionChannel.ANGULAR, response.channel());
        assertEquals(SUBMITTED, response.submittedAt());
        assertNull(response.decidedAt());
        assertNull(response.advisorSubject());
        assertTrue(entity.isDecisionConsistent());
    }

    @Test
    void decisionMetadataIsAtomicAndChronologicallyConsistent() {
        var entity = newRequest();
        assertThrows(IllegalArgumentException.class, () -> entity.recordDecision(CreditStatus.REFUSED, SUBMITTED, "advisor-test", null));
        assertThrows(IllegalArgumentException.class, () -> entity.recordDecision(CreditStatus.ACCEPTED, SUBMITTED.minusSeconds(1), "advisor-test", null));
        assertThrows(IllegalArgumentException.class, () -> entity.recordDecision(CreditStatus.ACCEPTED, SUBMITTED, " ", null));
        assertEquals(CreditStatus.PENDING, entity.getStatus());
        entity.recordDecision(CreditStatus.REFUSED, SUBMITTED.plusSeconds(1), "advisor-test", "Reason");
        assertTrue(entity.isDecisionConsistent());
        var response = mapper.toResponse(entity);
        assertEquals(CreditStatus.REFUSED, response.status());
        assertEquals("advisor-test", response.advisorSubject());
        assertEquals("Reason", response.decisionReason());
        assertEquals(SUBMITTED.plusSeconds(1), response.decidedAt());
        assertThrows(IllegalArgumentException.class, () -> entity.recordDecision(CreditStatus.ACCEPTED, SUBMITTED.plusSeconds(2), "advisor-test", null));
    }

    private CreditRequest newRequest() {
        return mapper.toEntity(new CreditRequestCreateDTO(new BigDecimal("123.456"), 12),
                "CREDIT-TEST", 42L, SubmissionChannel.ANGULAR, SUBMITTED);
    }
}
