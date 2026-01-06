package tn.iteam.dto;

import lombok.*;

import java.util.List;

/**
 * Payment History Response DTO
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PaymentHistoryDTO {

    private List<PaymentDetailsResponseDTO> payments;
    private Integer currentPage;
    private Integer totalPages;
    private Long totalElements;
}
