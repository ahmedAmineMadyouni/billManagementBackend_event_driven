package tn.iteam.exceptions;

import lombok.Getter;

/**
 * Exception thrown when duplicate payment is detected (idempotency)
 */
@Getter
public class DuplicatePaymentException extends RuntimeException {

    private final Long existingPaymentId;

    public DuplicatePaymentException(String message, Long existingPaymentId) {
        super(message);
        this.existingPaymentId = existingPaymentId;
    }
}
