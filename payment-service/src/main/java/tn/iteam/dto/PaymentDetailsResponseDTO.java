package tn.iteam.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.*;
import tn.iteam.common.model.PaymentMethod;
import tn.iteam.common.model.PaymentStatus;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Payment Details Response DTO
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PaymentDetailsResponseDTO {

    private Long paymentId;
    private Long clientId;
    private Double totalAmount;
    private String currency;
    private PaymentStatus status;
    private PaymentMethod paymentMethod;
    private List<Long> billIds;
    private Integer retryCount;
    private String errorMessage;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime createdAt;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime updatedAt;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime completedAt;
}
