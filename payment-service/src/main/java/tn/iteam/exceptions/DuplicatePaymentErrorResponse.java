package tn.iteam.exceptions;

import lombok.*;

import java.time.LocalDateTime;

/**
 * Duplicate Payment Error Response
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DuplicatePaymentErrorResponse {

    private LocalDateTime timestamp;
    private Integer status;
    private String error;
    private String message;
    private Long existingPaymentId;
}
