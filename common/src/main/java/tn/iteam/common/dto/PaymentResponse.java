package tn.iteam.common.dto;

import lombok.*;

import java.time.LocalDateTime;

/**
 * Response from payment provider
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaymentResponse {

    private boolean success;
    private String transactionId;
    private String providerName;
    private String providerTransactionId;
    private String errorMessage;
    private String errorCode;
    private LocalDateTime processedAt;
    private Long processingTimeMs;
    private Double feeAmount;
    private String feeCurrency;

}
