package tn.iteam.common.events;

import lombok.*;
import tn.iteam.common.model.PaymentStatus;

import java.time.LocalDateTime;

@Getter
@Setter
@ToString
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaymentStatusUpdateEvent {

    private Long paymentId;
    private PaymentStatus status;
    private String transactionId; // From payment provider
    private String providerName;  // Which provider processed it
    private String errorMessage;
    private Integer retryCount;
    private LocalDateTime updatedAt;

    @Builder.Default
    private LocalDateTime timestamp = LocalDateTime.now();

    @Builder.Default
    private String eventType = "PAYMENT_STATUS_UPDATED";
}
