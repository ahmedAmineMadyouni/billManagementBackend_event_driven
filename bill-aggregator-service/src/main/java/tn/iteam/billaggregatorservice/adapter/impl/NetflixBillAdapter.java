//package tn.iteam.billaggregatorservice.adapter.impl;
//
//import com.fasterxml.jackson.databind.JsonNode;
//import com.fasterxml.jackson.databind.ObjectMapper;
//import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
//import io.github.resilience4j.retry.annotation.Retry;
//import lombok.extern.slf4j.Slf4j;
//import org.springframework.beans.factory.annotation.Value;
//import org.springframework.http.HttpEntity;
//import org.springframework.http.HttpHeaders;
//import org.springframework.http.HttpMethod;
//import org.springframework.http.ResponseEntity;
//import org.springframework.stereotype.Component;
//import org.springframework.web.client.RestTemplate;
//import tn.iteam.billaggregatorservice.adapter.IBillAdapter;
//import tn.iteam.common.dto.UnifiedBillDTO;
//import tn.iteam.common.model.BillStatus;
//import tn.iteam.common.model.BillType;
//
//import java.time.LocalDate;
//import java.time.format.DateTimeFormatter;
//import java.util.*;
//
///**
// * Adapter for Netflix subscription bills via REST API
// * Calls external simulator endpoint
// */
//@Component
//@Slf4j
//public class NetflixBillAdapter implements IBillAdapter {
//
//    private static final String PROVIDER_NAME = "Netflix";
//    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");
//
//    @Value("${external.api.netflix.url:http://localhost:9003/api/netflix/subscription}")
//    private String netflixApiUrl;
//
//    @Value("${external.api.netflix.apiKey:demo-key-12345}")
//    private String apiKey;
//
//    @Value("${external.api.netflix.enabled:true}")
//    private boolean enabled;
//
//    private final RestTemplate restTemplate;
//    private final ObjectMapper objectMapper;
//
//    public NetflixBillAdapter(RestTemplate restTemplate, ObjectMapper objectMapper) {
//        this.restTemplate = restTemplate;
//        this.objectMapper = objectMapper;
//    }
//
//
//    @Override
//    @CircuitBreaker(name = "netflix", fallbackMethod = "fetchBillsFallback")
//    @Retry(name = "netflix")
//    public List<UnifiedBillDTO> fetchBills(String clientIdentifier) {
//        log.info("[Netflix] Fetching subscription bills for email: {}", clientIdentifier);
//
//        try {
//            // Netflix uses email as identifier
//            // Call REST endpoint with API key header
//            HttpHeaders headers = new HttpHeaders();
//            headers.set("X-API-Key", apiKey);
//            headers.set("Accept", "application/json");
//
//            HttpEntity<String> entity = new HttpEntity<>(headers);
//
//            String url = netflixApiUrl + "/" + clientIdentifier;
//            ResponseEntity<String> response = restTemplate.exchange(
//                    url,
//                    HttpMethod.GET,
//                    entity,
//                    String.class
//            );
//
//            // Parse REST response
//            List<UnifiedBillDTO> bills = parseRestResponse(response.getBody(), clientIdentifier);
//
//            log.info("[Netflix] Successfully fetched {} subscription bills", bills.size());
//
//            return bills;
//
//        } catch (Exception e) {
//            log.error("[Netflix] Error fetching bills for: {}", clientIdentifier, e);
//            throw new RuntimeException("Failed to fetch Netflix bills", e);
//        }
//    }
//
//    /**
//     * Parse Netflix REST response and map to UnifiedBillDTO
//     */
//    private List<UnifiedBillDTO> parseRestResponse(String responseBody, String clientIdentifier) {
//        List<UnifiedBillDTO> bills = new ArrayList<>();
//
//        try {
//            JsonNode root = objectMapper.readTree(responseBody);
//
//            // Netflix response format:
//            // {
//            //   "accountEmail": "user@example.com",
//            //   "accountName": "John Doe",
//            //   "subscriptionPlan": "Premium",
//            //   "billingHistory": [...]
//            // }
//
//            String clientName = root.path("accountName").asText();
//            String subscriptionPlan = root.path("subscriptionPlan").asText();
//            JsonNode billingHistory = root.path("billingHistory");
//
//            if (billingHistory.isArray()) {
//                for (JsonNode billing : billingHistory) {
//                    UnifiedBillDTO bill = mapNetflixBillToUnified(
//                            billing,
//                            clientIdentifier,
//                            clientName,
//                            subscriptionPlan
//                    );
//                    bills.add(bill);
//                }
//            }
//
//        } catch (Exception e) {
//            log.error("[Netflix] Error parsing REST response", e);
//        }
//
//        return bills;
//    }
//
//    /**
//     * Map Netflix-specific bill format to UnifiedBillDTO
//     */
//    private UnifiedBillDTO mapNetflixBillToUnified(
//            JsonNode billing,
//            String clientIdentifier,
//            String clientName,
//            String subscriptionPlan) {
//
//        // Parse dates
//        LocalDate issueDate = parseDate(billing.path("billingDate").asText());
//        LocalDate dueDate = parseDate(billing.path("nextBillingDate").asText());
//        LocalDate paymentDate = billing.has("paymentDate")
//                ? parseDate(billing.path("paymentDate").asText())
//                : null;
//
//        // Map status (Netflix uses: pending, paid, failed, cancelled)
//        String netflixStatus = billing.path("paymentStatus").asText();
//        BillStatus status = mapNetflixStatus(netflixStatus);
//
//        // Store provider-specific data
//        Map<String, Object> providerData = new HashMap<>();
//        providerData.put("subscriptionPlan", subscriptionPlan);
//        providerData.put("invoiceId", billing.path("invoiceId").asText());
//        providerData.put("paymentMethod", billing.path("paymentMethod").asText());
//        providerData.put("currency", billing.path("currency").asText());
//        providerData.put("tax", billing.path("tax").asDouble());
//        providerData.put("subtotal", billing.path("subtotal").asDouble());
//
//        if (billing.has("failureReason")) {
//            providerData.put("failureReason", billing.path("failureReason").asText());
//        }
//
//        // Build description
//        String billingPeriod = billing.path("billingPeriod").asText();
//        String description = String.format("Netflix %s - %s", subscriptionPlan, billingPeriod);
//
//        return UnifiedBillDTO.builder()
//                .providerName(PROVIDER_NAME)
//                .billType(BillType.NETFLIX)
//                .providerBillId(billing.path("invoiceId").asText())
//                .clientIdentifier(clientIdentifier)
//                .clientName(clientName)
//                .referenceNumber(billing.path("invoiceId").asText())
//                .description(description)
//                .amount(billing.path("totalAmount").asDouble())
//                .currency(billing.path("currency").asText("USD"))
//                .status(status)
//                .issueDate(issueDate)
//                .dueDate(dueDate)
//                .paymentDate(paymentDate)
//                .consumptionDetails(null) // No consumption for subscription
//                .providerSpecificData(providerData)
//                .build();
//    }
//
//    /**
//     * Map Netflix status to unified BillStatus
//     */
//    private BillStatus mapNetflixStatus(String netflixStatus) {
//        return switch (netflixStatus.toLowerCase()) {
//            case "pending", "processing" -> BillStatus.PENDING;
//            case "paid", "completed" -> BillStatus.PAID;
//            case "cancelled", "refunded" -> BillStatus.CANCELLED;
//            case "failed", "overdue" -> BillStatus.OVERDUE;
//            default -> BillStatus.PENDING;
//        };
//    }
//
//    /**
//     * Parse date string to LocalDate
//     */
//    private LocalDate parseDate(String dateStr) {
//        try {
//            return LocalDate.parse(dateStr, DATE_FORMATTER);
//        } catch (Exception e) {
//            log.warn("[Netflix] Error parsing date: {}", dateStr);
//            return null;
//        }
//    }
//
//    /**
//     * Fallback method when circuit breaker opens
//     */
//    public List<UnifiedBillDTO> fetchBillsFallback(String clientIdentifier, Exception e) {
//        log.error("[Netflix] Circuit breaker activated - fallback for: {}", clientIdentifier);
//        return Collections.emptyList();
//    }
//
//    @Override
//    public BillType getBillType() {
//        return BillType.NETFLIX;
//    }
//
//    @Override
//    public String getProviderName() {
//        return PROVIDER_NAME;
//    }
//
//    @Override
//    public boolean isAvailable() {
//        return enabled;
//    }
//
//    @Override
//    public boolean validateClientIdentifier(String identifier) {
//        // Email validation
//        return identifier != null &&
//                identifier.matches("^[A-Za-z0-9+_.-]+@(.+)$");
//    }
//}
