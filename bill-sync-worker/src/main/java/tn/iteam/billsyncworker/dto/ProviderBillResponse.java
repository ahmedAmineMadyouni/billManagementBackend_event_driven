package tn.iteam.billsyncworker.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.*;
import tn.iteam.common.dto.UnifiedBillDTO;

import java.time.LocalDateTime;

/**
 * Response from external provider
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProviderBillResponse {

    private String externalBillId;
    private String accountNumber;
    private Double amount;
    private String currency;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime dueDate;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime issueDate;

    private String status; // UNPAID, PAID, OVERDUE
    private String providerName;
    private String providerData; // Raw JSON data

    // Conversion from UnifiedBillDTO
    public static ProviderBillResponse fromUnifiedBillDTO(UnifiedBillDTO unifiedBill) {
        return ProviderBillResponse.builder()
                .externalBillId(unifiedBill.getProviderBillId())
                .accountNumber(unifiedBill.getClientIdentifier())
                .amount(unifiedBill.getAmount())
                .currency(unifiedBill.getCurrency())
                .dueDate(unifiedBill.getDueDate() != null ? unifiedBill.getDueDate().atStartOfDay() : null)
                .issueDate(unifiedBill.getIssueDate() != null ? unifiedBill.getIssueDate().atStartOfDay() : null)
                .status(unifiedBill.getStatus().name())
                .providerName(unifiedBill.getProviderName())
                .providerData(unifiedBill.getProviderSpecificData().toString())
                .build();
    }
}
