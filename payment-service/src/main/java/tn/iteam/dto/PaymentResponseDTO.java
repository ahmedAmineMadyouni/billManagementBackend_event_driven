package tn.iteam.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.*;
import tn.iteam.common.model.PaymentMethod;
import tn.iteam.common.model.PaymentStatus;

import java.time.LocalDateTime;

/**
 * Payment Response DTO
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PaymentResponseDTO {

    private Long paymentId;
    private PaymentStatus status;
    private String message;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime createdAt;

    private Double totalAmount;
    private String currency;
    private PaymentMethod paymentMethod;
}
