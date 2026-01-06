package tn.iteam.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.*;
import tn.iteam.common.model.PaymentMethod;

import java.util.List;

/**
 * Payment Initiation Request DTO
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PaymentInitiationRequest {

    @NotNull(message = "Client ID is required")
    private Long clientId;

    @NotEmpty(message = "At least one bill ID is required")
    @Size(min = 1, max = 50, message = "Bill IDs must be between 1 and 50")
    private List<@NotNull Long> billIds;

    @NotNull(message = "Payment method is required")
    private PaymentMethod paymentMethod;

    @NotNull(message = "Provider type is required")
    private String providerType; // "SONEDE", "STEG", "NETFLIX", etc.


    @Pattern(regexp = "^[A-Z]{3}$", message = "Currency must be 3-letter ISO code (e.g., TND, USD)")
    private String currency = "TND";

    @NotNull(message = "Payment details are required")
    @Valid
    private PaymentDetailsDTO paymentDetails;
}
