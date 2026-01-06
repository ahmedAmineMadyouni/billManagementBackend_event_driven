package tn.iteam.exceptions;


import lombok.Getter;

/**
 * Exception thrown when payment is not found
 */
@Getter
public class PaymentNotFoundException extends RuntimeException {

    public PaymentNotFoundException(String message) {
        super(message);
    }
}
