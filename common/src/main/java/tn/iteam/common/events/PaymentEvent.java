package tn.iteam.common.events;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.*;
import tn.iteam.common.model.PaymentMethod;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Event published when a payment is initiated
 * Consumed by Payment Processor Worker
 * ✅ UPDATED: Added providerType field for proper routing to simulator
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@ToString
public class PaymentEvent {

    private Long paymentId;
    private Long clientId;
    private List<Long> billIds;

    // ✅ CRITICAL FIELD: Provider type determines which simulator endpoint to call
    // Values: "SONEDE", "STEG", "NETFLIX", "ORANGE", "TUNISIE_TELECOM"
    // This replaces payment method as the routing key
    private String providerType;

    private Double totalAmount;
    private String currency;
    private PaymentMethod paymentMethod;


    // Payment method details (encrypted in production)
    private PaymentDetails paymentDetails;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime timestamp;

    private String eventType; // PAYMENT_INITIATED, PAYMENT_RETRY

    /**
     * Payment Details for different payment methods
     */
    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PaymentDetails{
        // Credit/Debit Card
        private String cardNumber;
        private String cardHolderName;
        private String expiryDate;
        private String cvv;

        // Mobile Money
        private String phoneNumber;
        private String provider; // D17, Sobflous, Orange Money

        // Bank Transfer
        private String iban;
        private String bankName;

        // E-Wallet
        private String walletId;
        private String walletProvider;
    }

}
