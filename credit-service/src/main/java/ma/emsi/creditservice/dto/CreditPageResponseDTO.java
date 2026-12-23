package ma.emsi.creditservice.dto;

import org.springframework.data.domain.Page;

import java.util.List;

/** Stable HTTP representation independent of the Spring Data Page implementation. */
public record CreditPageResponseDTO(List<CreditRequestResponseDTO> content, int page, int size,
                                    long totalElements, int totalPages) {
    public static CreditPageResponseDTO from(Page<CreditRequestResponseDTO> result) {
        return new CreditPageResponseDTO(result.getContent(), result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages());
    }
}
