package tn.iteam.paymentprocessorworker.client.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;
import tn.iteam.common.dto.PaymentResponse;
import tn.iteam.common.events.PaymentEvent;
import tn.iteam.common.model.PaymentMethod;
import tn.iteam.paymentprocessorworker.client.IPaymentProviderClient;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * STEG Payment Client
 * Calls simulator REST endpoint for electricity bill payments
 */
@Component
@Slf4j
public class StegPaymentClient implements IPaymentProviderClient {

    private static final String PROVIDER_NAME = "STEG";
    private static final String PROVIDER_TYPE = "STEG";

    @Value("${payment.provider.steg.url:http://localhost:9000/steg/api/v1/payments}")
    private String paymentUrl;

    @Value("${payment.provider.simulator.api-key:simulator-api-key-123}")
    private String apiKey;

    @Value("${payment.provider.steg.enabled:true}")
    private boolean enabled;

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    public StegPaymentClient(RestTemplate restTemplate, ObjectMapper objectMapper) {
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    @CircuitBreaker(name = "stegPayment", fallbackMethod = "processPaymentFallback")
    @Retry(name = "stegPayment")
    public PaymentResponse processPayment(String providerType, Double amount,
                                          String currency, PaymentEvent event) {

        log.info("[STEG-PAYMENT] Processing payment: {} for {} bills",
                event.getPaymentId(), event.getBillIds().size());

        try {
            // ✅ Convert Long billIds to String
            List<String> billIdStrings = event.getBillIds().stream()
                    .map(String::valueOf)
                    .toList();

            // Build STEG payment request
            Map<String, Object> request = new HashMap<>();
            request.put("clientId", event.getClientId()); // Extracted from event
            request.put("billIds", billIdStrings); // Extract from event
            request.put("paymentMethod", event.getPaymentMethod().name());
            request.put("cardNumber",  event.getPaymentDetails().getCardNumber());
            request.put("cardHolderName",  event.getPaymentDetails().getCardHolderName());
            request.put("expiryDate",  event.getPaymentDetails().getExpiryDate());
            request.put("cvv",  event.getPaymentDetails().getCvv());
            request.put("idempotencyKey", generateIdempotencyKey(event));
            request.put("timestamp", LocalDateTime.now().toString());

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("X-API-Key", apiKey);

            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(request, headers);

            ResponseEntity<String> response = restTemplate.postForEntity(
                    paymentUrl,
                    entity,
                    String.class
            );

            PaymentResponse paymentResponse = parseRestResponse(response.getBody());

            log.info("[STEG-PAYMENT] Payment processed: {} - Status: {}",
                    paymentResponse.getTransactionId(),
                    paymentResponse.isSuccess() ? "SUCCESS" : "FAILED");

            return paymentResponse;

        } catch (Exception e) {
            log.error("[STEG-PAYMENT] Error processing payment", e);
            throw new RuntimeException("STEG payment processing failed", e);
        }
    }

    private PaymentResponse parseRestResponse(String responseBody) {
        try {
            JsonNode root = objectMapper.readTree(responseBody);

            return PaymentResponse.builder()
                    .success(root.path("success").asBoolean())
                    .transactionId(root.path("transactionId").asText())
                    .providerName(PROVIDER_NAME)
                    .providerTransactionId(root.path("providerReference").asText())
                    .errorMessage(root.has("errorMessage") ? root.path("errorMessage").asText() : null)
                    .errorCode(root.has("errorCode") ? root.path("errorCode").asText() : null)
                    .processedAt(LocalDateTime.now())
                    .feeAmount(root.path("fee").asDouble(0.0))
                    .feeCurrency("TND")
                    .build();

        } catch (Exception e) {
            log.error("[STEG-PAYMENT] Error parsing response", e);
            return PaymentResponse.builder()
                    .success(false)
                    .providerName(PROVIDER_NAME)
                    .errorMessage("Failed to parse provider response")
                    .build();
        }
    }

    public PaymentResponse processPaymentFallback(PaymentEvent event, Exception e) {
        log.error("[STEG-PAYMENT] Circuit breaker activated for payment: {}",
                event.getPaymentId(), e);

        return PaymentResponse.builder()
                .success(false)
                .providerName(PROVIDER_NAME)
                .errorMessage("STEG payment service temporarily unavailable")
                .errorCode("CIRCUIT_BREAKER_OPEN")
                .processedAt(LocalDateTime.now())
                .build();
    }

    private String generateIdempotencyKey(PaymentEvent event) {
        return "PAY-" + event.getPaymentId() + "-" + System.currentTimeMillis();
    }

    @Override
    public String getProviderName() {
        return PROVIDER_NAME;
    }

    @Override
    public boolean supports(PaymentMethod method) {
        return false;
    }

    @Override
    public boolean supportsProvider(String providerType) {
        return PROVIDER_TYPE.equalsIgnoreCase(providerType);
    }

    @Override
    public boolean isAvailable() {
        return enabled;
    }
}
