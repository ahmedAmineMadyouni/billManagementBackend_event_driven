package tn.iteam.paymentprocessorworker.client;

import tn.iteam.common.dto.PaymentResponse;
import tn.iteam.common.events.PaymentEvent;
import tn.iteam.common.model.PaymentMethod;

/**
 * Interface for payment provider clients
 * Each client calls external payment simulator
 */
public interface IPaymentProviderClient {

    /**
     * Process payment with provider
     * @param providerType Provider type (SONEDE, STEG, NETFLIX, etc.)
     * @param amount Payment amount
     * @param currency Currency code
     * @param event Payment details (card/mobile/bank info)
     * @return Payment response from provider
     */
    PaymentResponse processPayment(
            String providerType,
            Double amount,
            String currency,
            PaymentEvent event);

    /**
     * Get provider name
     */
    String getProviderName();

    /**
     * Check if this client supports the payment method
     */
    boolean supports(PaymentMethod method);

    /**
     * Check if this client supports the given provider type
     * @param providerType Provider type to check
     * @return true if supported
     */
    boolean supportsProvider(String providerType);

    /**
     * Check if provider is available
     */
    boolean isAvailable();

}
