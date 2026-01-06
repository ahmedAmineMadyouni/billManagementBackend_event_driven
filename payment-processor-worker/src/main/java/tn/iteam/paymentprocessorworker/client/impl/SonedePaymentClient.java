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
import java.util.Map;

/**
 * SONEDE Payment Client
 * Calls simulator GraphQL endpoint for water bill payments
 */
@Component
@Slf4j
public class SonedePaymentClient implements IPaymentProviderClient {

    private static final String PROVIDER_NAME = "SONEDE";
    private static final String PROVIDER_TYPE = "SONEDE";

    @Value("${payment.provider.sonede.url:http://localhost:9000/graphql}")
    private String graphqlUrl;

    @Value("${payment.simulator.api-key:simulator-api-key-123}")
    private String apiKey;

    @Value("${payment.provider.sonede.enabled:true}")
    private boolean enabled;

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    public SonedePaymentClient(RestTemplate restTemplate, ObjectMapper objectMapper) {
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    @CircuitBreaker(name = "sonedePayment", fallbackMethod = "processPaymentFallback")
    @Retry(name = "sonedePayment")
    public PaymentResponse processPayment(String providerType, Double amount,
                                          String currency, PaymentEvent event) {

        log.info("[SONEDE-PAYMENT] Processing payment: {} for {} bills", event.getPaymentId(), event.getBillIds().size());

        try {
            // ✅ Extract bill ID (SONEDE only supports single bill payment)
            if (event.getBillIds().isEmpty()) {
                throw new IllegalArgumentException("At least one bill ID required");
            }
            String billId = String.valueOf(event.getBillIds().get(0));

            // Build GraphQL mutation
            String mutation = buildPaymentMutation(billId, event.getPaymentMethod().name(), event.getTotalAmount(), event.getCurrency(), event.getPaymentDetails());

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("X-API-Key", apiKey);

            Map<String, Object> requestBody = new HashMap<>();
            requestBody.put("query", mutation);

            HttpEntity<Map<String, Object>> request = new HttpEntity<>(requestBody, headers);

            // Call GraphQL endpoint
            ResponseEntity<String> response = restTemplate.postForEntity(
                    graphqlUrl,
                    request,
                    String.class
            );

            PaymentResponse paymentResponse = parseGraphQLResponse(response.getBody());

            log.info("[SONEDE-PAYMENT] Payment processed: {} - Status: {}",
                    paymentResponse.getTransactionId(),
                    paymentResponse.isSuccess() ? "SUCCESS" : "FAILED");

            return paymentResponse;

        } catch (Exception e) {
            log.error("[SONEDE-PAYMENT] Error processing payment", e);
            throw new RuntimeException("SONEDE payment processing failed", e);
        }
    }

    private String buildPaymentMutation(
            String billId,
            String paymentMethod,
            Double amount,
            String currency,
            PaymentEvent.PaymentDetails details) {
        return String.format("""
            mutation {
              payBill(input: {
                billId: "%s"
                paymentMethod: "%s"
                cardNumber: "%s"
                cardHolderName: "%s"
                expiryDate: "%s"
                cvv: "%s"
              }) {
                success
                transactionId
                providerTransactionId
                amount
                currency
                errorCode
                errorMessage
                processedAt
                feeAmount
                processingTimeMs
              }
            }
            """,
                billId, // Extracted from event
                paymentMethod,
                maskCardNumber(details.getCardNumber()),
                details.getCardHolderName(),
                details.getExpiryDate(),
                "***" // Never send real CVV in logs
        );
    }

    private PaymentResponse parseGraphQLResponse(String responseBody) {
        try {
            JsonNode root = objectMapper.readTree(responseBody);
            JsonNode data = root.path("data").path("payBill");

            return PaymentResponse.builder()
                    .success(data.path("success").asBoolean())
                    .transactionId(data.path("transactionId").asText())
                    .providerName(PROVIDER_NAME)
                    .providerTransactionId(data.path("providerTransactionId").asText())
                    .errorMessage(data.has("errorMessage") ? data.path("errorMessage").asText() : null)
                    .errorCode(data.has("errorCode") ? data.path("errorCode").asText() : null)
                    .processedAt(LocalDateTime.now())
                    .feeAmount(data.path("feeAmount").asDouble(0.0))
                    .feeCurrency("TND")
                    .processingTimeMs((long) data.path("processingTimeMs").asInt(0))
                    .build();

        } catch (Exception e) {
            log.error("[SONEDE-PAYMENT] Error parsing GraphQL response", e);
            return PaymentResponse.builder()
                    .success(false)
                    .providerName(PROVIDER_NAME)
                    .errorMessage("Failed to parse provider response")
                    .build();
        }
    }

    public PaymentResponse processPaymentFallback(PaymentEvent event, Exception e) {
        log.error("[SONEDE-PAYMENT] Circuit breaker activated for payment: {}",
                event.getPaymentId(), e);

        return PaymentResponse.builder()
                .success(false)
                .providerName(PROVIDER_NAME)
                .errorMessage("SONEDE payment service temporarily unavailable")
                .errorCode("CIRCUIT_BREAKER_OPEN")
                .processedAt(LocalDateTime.now())
                .build();
    }

    private String maskCardNumber(String cardNumber) {
        if (cardNumber == null || cardNumber.length() < 4) {
            return "****";
        }
        return "**** **** **** " + cardNumber.substring(cardNumber.length() - 4);
    }

    @Override
    public String getProviderName() {
        return PROVIDER_NAME;
    }

    @Override
    public boolean supportsProvider(String providerType) {
        return PROVIDER_TYPE.equalsIgnoreCase(providerType);
    }

    @Override
    public boolean isAvailable() {
        return enabled;
    }

    @Override
    public boolean supports(PaymentMethod method) {
        return false;
    }
}
