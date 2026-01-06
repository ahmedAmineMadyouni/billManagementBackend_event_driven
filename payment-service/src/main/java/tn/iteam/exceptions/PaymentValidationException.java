package tn.iteam.exceptions;

import lombok.Getter;

/**
 * Exception thrown when payment validation fails
 */
@Getter
public class PaymentValidationException extends RuntimeException {

    public PaymentValidationException(String message) {
        super(message);
    }
}
