//package tn.iteam.paymentprocessorworker.client.impl;
//
//import com.fasterxml.jackson.databind.JsonNode;
//import com.fasterxml.jackson.databind.ObjectMapper;
//import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
//import io.github.resilience4j.retry.annotation.Retry;
//import lombok.extern.slf4j.Slf4j;
//import org.springframework.beans.factory.annotation.Value;
//import org.springframework.http.HttpEntity;
//import org.springframework.http.HttpHeaders;
//import org.springframework.http.MediaType;
//import org.springframework.http.ResponseEntity;
//import org.springframework.stereotype.Component;
//import org.springframework.web.client.RestTemplate;
//import tn.iteam.common.dto.PaymentResponse;
//import tn.iteam.common.events.PaymentEvent;
//import tn.iteam.common.model.PaymentMethod;
//import tn.iteam.paymentprocessorworker.client.IPaymentProviderClient;
//
//import java.time.LocalDateTime;
//import java.util.HashMap;
//import java.util.Map;
//
///**
// * Credit/Debit Card Payment Client
// * Calls external payment simulator
// */
//@Component
//@Slf4j
//public class CreditCardPaymentClient implements IPaymentProviderClient {
//
//    private static final String PROVIDER_NAME = "CardPaymentGateway";
//
//    @Value("${payment.provider.card.url:http://localhost:9010/api/payments/card}")
//    private String providerUrl;
//
//    @Value("${payment.provider.card.apiKey:demo-card-key-12345}")
//    private String apiKey;
//
//    @Value("${payment.provider.card.enabled:true}")
//    private boolean enabled;
//
//    private final RestTemplate restTemplate;
//    private final ObjectMapper objectMapper;
//
//    public CreditCardPaymentClient(RestTemplate restTemplate, ObjectMapper objectMapper) {
//        this.restTemplate = restTemplate;
//        this.objectMapper = objectMapper;
//    }
//
//    @Override
//    @CircuitBreaker(name = "cardPayment", fallbackMethod = "processPaymentFallback")
//    @Retry(name = "cardPayment")
//    public PaymentResponse processPayment(Double amount, String currency, PaymentEvent.PaymentDetails details) {
//        log.info("[CARD-PAYMENT] Processing card payment: {} {}", amount, currency);
//
//        try {
//            // Build request
//            Map<String, Object> request = new HashMap<>();
//            request.put("amount", amount);
//            request.put("currency", currency);
//            request.put("cardNumber", maskCardNumber(details.getCardNumber()));
//            request.put("cardHolderName", details.getCardHolderName());
//            request.put("expiryDate", details.getExpiryDate());
//            request.put("cvv", "***"); // Never log CVV
//            request.put("timestamp", LocalDateTime.now().toString());
//
//            // Set headers
//            HttpHeaders headers = new HttpHeaders();
//            headers.setContentType(MediaType.APPLICATION_JSON);
//            headers.set("X-API-Key", apiKey);
//            headers.set("X-Provider", PROVIDER_NAME);
//
//            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(request, headers);
//
//            // Call external simulator
//            ResponseEntity<String> response = restTemplate.postForEntity(
//                    providerUrl,
//                    entity,
//                    String.class
//            );
//
//            // Parse response
//            PaymentResponse paymentResponse = parseProviderResponse(response.getBody());
//
//            log.info("[CARD-PAYMENT] Payment processed: {} - Status: {}",
//                    paymentResponse.getTransactionId(),
//                    paymentResponse.isSuccess() ? "SUCCESS" : "FAILED");
//
//            return paymentResponse;
//
//        } catch (Exception e) {
//            log.error("[CARD-PAYMENT] Error processing payment", e);
//            throw new RuntimeException("Card payment processing failed", e);
//        }
//    }
//
//    /**
//     * Parse provider response
//     */
//    private PaymentResponse parseProviderResponse(String responseBody) {
//        try {
//            JsonNode root = objectMapper.readTree(responseBody);
//
//            return PaymentResponse.builder()
//                    .success(root.path("status").asText().equalsIgnoreCase("SUCCESS"))
//                    .transactionId(root.path("transactionId").asText())
//                    .providerName(PROVIDER_NAME)
//                    .providerTransactionId(root.path("providerRefId").asText())
//                    .errorMessage(root.has("errorMessage") ? root.path("errorMessage").asText() : null)
//                    .errorCode(root.has("errorCode") ? root.path("errorCode").asText() : null)
//                    .processedAt(LocalDateTime.now())
//                    .feeAmount(root.has("fee") ? root.path("fee").asDouble() : 0.0)
//                    .feeCurrency(root.path("currency").asText())
//                    .build();
//
//        } catch (Exception e) {
//            log.error("[CARD-PAYMENT] Error parsing response", e);
//            return PaymentResponse.builder()
//                    .success(false)
//                    .errorMessage("Failed to parse provider response")
//                    .build();
//        }
//    }
//
//    /**
//     * Fallback when circuit breaker opens
//     */
//    public PaymentResponse processPaymentFallback(
//            Double amount,
//            String currency,
//            PaymentEvent.PaymentDetails details,
//            Exception e) {
//
//        log.error("[CARD-PAYMENT] Circuit breaker activated - fallback", e);
//
//        return PaymentResponse.builder()
//                .success(false)
//                .providerName(PROVIDER_NAME)
//                .errorMessage("Card payment service temporarily unavailable")
//                .errorCode("CIRCUIT_BREAKER_OPEN")
//                .processedAt(LocalDateTime.now())
//                .build();
//    }
//
//    /**
//     * Mask card number for logging
//     */
//    private String maskCardNumber(String cardNumber) {
//        if (cardNumber == null || cardNumber.length() < 4) {
//            return "****";
//        }
//        return "**** **** **** " + cardNumber.substring(cardNumber.length() - 4);
//    }
//
//    @Override
//    public String getProviderName() {
//        return PROVIDER_NAME;
//    }
//
//    @Override
//    public boolean supports(PaymentMethod method) {
//        return method == PaymentMethod.CREDIT_CARD || method == PaymentMethod.DEBIT_CARD;
//    }
//
//    @Override
//    public boolean isAvailable() {
//        return enabled;
//    }
//}
