package tn.iteam.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.*;

/**
 * Payment Details DTO (matches PaymentEvent.PaymentDetails)
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PaymentDetailsDTO {

    // Credit Card
    @Pattern(regexp = "^[0-9]{13,19}$", message = "Invalid card number")
    private String cardNumber;

    @Size(min = 2, max = 100, message = "Card holder name must be between 2 and 100 characters")
    private String cardHolderName;

    @Pattern(regexp = "^(0[1-9]|1[0-2])/[0-9]{2}$", message = "Expiry date must be in MM/YY format")
    private String expiryDate;

    @Pattern(regexp = "^[0-9]{3,4}$", message = "CVV must be 3 or 4 digits")
    private String cvv;

    // Mobile Money
    @Pattern(regexp = "^[+]?[0-9]{8,15}$", message = "Invalid phone number")
    private String phoneNumber;

    @Pattern(regexp = "^(D17|SOBFLOUS|ORANGE_MONEY)$", message = "Provider must be D17, SOBFLOUS, or ORANGE_MONEY")
    private String provider;

    // Bank Transfer
    @Pattern(regexp = "^[A-Z]{2}[0-9]{2}[A-Z0-9]{1,30}$", message = "Invalid IBAN format")
    private String iban;

    @Size(min = 2, max = 100, message = "Bank name must be between 2 and 100 characters")
    private String bankName;

    // E-Wallet
    @Size(min = 5, max = 100, message = "Wallet ID must be between 5 and 100 characters")
    private String walletId;

    @Size(min = 2, max = 50, message = "Wallet provider must be between 2 and 50 characters")
    private String walletProvider;
}
