package ma.emsi.creditservice.mappers;

import ma.emsi.creditservice.dto.CreditRequestCreateDTO;
import ma.emsi.creditservice.dto.CreditRequestResponseDTO;
import ma.emsi.creditservice.entities.CreditRequest;
import ma.emsi.creditservice.enums.SubmissionChannel;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class CreditRequestMapper {
    public CreditRequest toEntity(CreditRequestCreateDTO dto, String reference, Long customerId,
                                  SubmissionChannel channel, Instant submittedAt) {
        return new CreditRequest(reference, customerId, dto.amount(), dto.durationMonths(), channel, submittedAt);
    }

    public CreditRequestResponseDTO toResponse(CreditRequest request) {
        return new CreditRequestResponseDTO(request.getId(), request.getReference(), request.getCustomerId(),
                request.getAmount(), request.getDurationMonths(), request.getStatus(), request.getChannel(),
                request.getSubmittedAt(), request.getDecidedAt(), request.getAdvisorSubject(),
                request.getDecisionReason(), request.getVersion());
    }
}
