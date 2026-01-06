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
// * Mobile Money Payment Client (D17, Sobflous)
// * Calls external payment simulator
// */
//@Component
//@Slf4j
//public class MobileMoneyPaymentClient implements IPaymentProviderClient {
//
//    private static final String PROVIDER_NAME = "MobileMoneyGateway";
//
//    @Value("${payment.provider.mobilemoney.url:http://localhost:9011/api/payments/mobile}")
//    private String providerUrl;
//
//    @Value("${payment.provider.mobilemoney.apiKey:demo-mobile-key-67890}")
//    private String apiKey;
//
//    @Value("${payment.provider.mobilemoney.enabled:true}")
//    private boolean enabled;
//
//    private final RestTemplate restTemplate;
//    private final ObjectMapper objectMapper;
//
//    public MobileMoneyPaymentClient(RestTemplate restTemplate, ObjectMapper objectMapper) {
//        this.restTemplate = restTemplate;
//        this.objectMapper = objectMapper;
//    }
//
//    @Override
//    @CircuitBreaker(name = "mobileMoneyPayment", fallbackMethod = "processPaymentFallback")
//    @Retry(name = "mobileMoneyPayment")
//    public PaymentResponse processPayment(
//            Double amount,
//            String currency,
//            PaymentEvent.PaymentDetails details) {
//
//        log.info("[MOBILE-MONEY] Processing mobile money payment: {} {}", amount, currency);
//        log.info("[MOBILE-MONEY] Provider: {}, Phone: {}",
//                details.getProvider(),
//                maskPhoneNumber(details.getPhoneNumber()));
//
//        try {
//            // Build request
//            Map<String, Object> request = new HashMap<>();
//            request.put("amount", amount);
//            request.put("currency", currency);
//            request.put("phoneNumber", details.getPhoneNumber());
//            request.put("provider", details.getProvider()); // D17, Sobflous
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
//            log.info("[MOBILE-MONEY] Payment processed: {} - Status: {}",
//                    paymentResponse.getTransactionId(),
//                    paymentResponse.isSuccess() ? "SUCCESS" : "FAILED");
//
//            return paymentResponse;
//
//        } catch (Exception e) {
//            log.error("[MOBILE-MONEY] Error processing payment", e);
//            throw new RuntimeException("Mobile money payment processing failed", e);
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
//            log.error("[MOBILE-MONEY] Error parsing response", e);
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
//        log.error("[MOBILE-MONEY] Circuit breaker activated - fallback", e);
//
//        return PaymentResponse.builder()
//                .success(false)
//                .providerName(PROVIDER_NAME)
//                .errorMessage("Mobile money service temporarily unavailable")
//                .errorCode("CIRCUIT_BREAKER_OPEN")
//                .processedAt(LocalDateTime.now())
//                .build();
//    }
//
//    /**
//     * Mask phone number for logging
//     */
//    private String maskPhoneNumber(String phoneNumber) {
//        if (phoneNumber == null || phoneNumber.length() < 4) {
//            return "****";
//        }
//        return phoneNumber.substring(0, 4) + "****" + phoneNumber.substring(phoneNumber.length() - 2);
//    }
//
//    @Override
//    public String getProviderName() {
//        return PROVIDER_NAME;
//    }
//
//    @Override
//    public boolean supports(PaymentMethod method) {
//        return method == PaymentMethod.MOBILE_MONEY;
//    }
//
//    @Override
//    public boolean isAvailable() {
//        return enabled;
//    }
//}
