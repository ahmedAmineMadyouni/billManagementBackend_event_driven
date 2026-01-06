package tn.iteam.billsyncworker.adapter.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;
import tn.iteam.billsyncworker.adapter.IBillAdapter;
import tn.iteam.common.dto.UnifiedBillDTO;
import tn.iteam.common.model.BillStatus;
import tn.iteam.common.model.BillType;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Adapter for Netflix subscription bills via REST API
 * Calls external simulator endpoint
 */
@Component
@Slf4j
public class NetflixBillAdapter implements IBillAdapter {

    private static final String PROVIDER_NAME = "Netflix";
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    @Value("${external.api.netflix.url:http://localhost:9000/netflix/api/v1}")
    private String netflixApiUrl;

    @Value("${external.api.netflix.apiKey:simulator-api-key-123}")
    private String apiKey;

    @Value("${external.api.netflix.enabled:true}")
    private boolean enabled;

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    public NetflixBillAdapter(RestTemplate restTemplate, ObjectMapper objectMapper) {
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
    }


    @Override
    @CircuitBreaker(name = "netflix", fallbackMethod = "fetchBillsFallback")
    @Retry(name = "netflix")
    public List<UnifiedBillDTO> fetchBills(String clientIdentifier) {
        log.info("[Netflix] Fetching subscription bills for user ID: {}", clientIdentifier);

        try {

            // Call REST endpoint with API key header
            HttpHeaders headers = new HttpHeaders();
            headers.set("X-API-Key", apiKey);
            headers.set("Accept", "application/json");

            HttpEntity<String> entity = new HttpEntity<>(headers);
            // Netflix uses user ID (which is the client ID from BillManagement)
            Long id = Long.parseLong(clientIdentifier);
            String url = netflixApiUrl + "/users/" + id + "/invoices";

            ResponseEntity<String> response = restTemplate.exchange(
                    url,
                    HttpMethod.GET,
                    entity,
                    String.class
            );

            // Parse REST response
            List<UnifiedBillDTO> bills = parseRestResponse(response.getBody(), clientIdentifier);

            log.info("[Netflix] Successfully fetched {} subscription bills", bills.size());

            return bills;

        } catch (Exception e) {
            log.error("[Netflix] Error fetching bills for: {}", clientIdentifier, e);
            throw new RuntimeException("Failed to fetch Netflix bills", e);
        }
    }

    /**
     * Parse Netflix REST response and map to UnifiedBillDTO
     * * Simulator returns: { userId, invoices[], subscriptionStatus, nextBillingDate }
     */
    private List<UnifiedBillDTO> parseRestResponse(String responseBody, String clientIdentifier) {
        List<UnifiedBillDTO> bills = new ArrayList<>();

        try {
            JsonNode root = objectMapper.readTree(responseBody);

            // Extract client info
            Long userId = root.path("userId").asLong();
            String subscriptionStatus = root.path("subscriptionStatus").asText("ACTIVE");
            JsonNode invoices = root.path("invoices");
            LocalDate dueDate = parseDate(root.path("nextBillingDate").asText());



            if (invoices.isArray()) {
                for (JsonNode invoice : invoices) {
                    UnifiedBillDTO bill = mapNetflixBillToUnified(
                            invoice,
                            clientIdentifier,
                            "Netflix User", // Client name not provided by simulator
                            subscriptionStatus,
                            dueDate
                    );
                    bills.add(bill);
                }
            }

        } catch (Exception e) {
            log.error("[Netflix] Error parsing REST response", e);
        }

        return bills;
    }

    /**
     * Map Netflix-specific bill format to UnifiedBillDTO
     * * Simulator format: { invoiceId, amount, currency, description, billingDate, status }
     */
    private UnifiedBillDTO mapNetflixBillToUnified(
            JsonNode invoice,
            String clientIdentifier,
            String clientName,
            String subscriptionStatus,
            LocalDate dueDate) {



        // Parse dates
        LocalDate issueDate = parseDate(invoice.path("billingDate").asText());


        // Map status (Netflix uses: UNPAID, PAID, OVERDUE, CANCELLED)
        String netflixStatus = invoice.path("status").asText();
        BillStatus status = mapNetflixStatus(netflixStatus);

        // Store provider-specific data
        Map<String, Object> providerData = new HashMap<>();
        providerData.put("subscriptionStatus", subscriptionStatus);
        providerData.put("invoiceId", invoice.path("invoiceId").asText());
        providerData.put("currency", invoice.path("currency").asText());

        if (invoice.has("failureReason")) {
            providerData.put("failureReason", invoice.path("failureReason").asText());
        }

        // Build description
//        String billingPeriod = invoice.path("billingPeriod").asText();
        String description = invoice.path("description").asText("Netflix Subscription");

        return UnifiedBillDTO.builder()
                .providerName(PROVIDER_NAME)
                .billType(BillType.NETFLIX)
                .providerBillId(invoice.path("invoiceId").asText())
                .clientIdentifier(clientIdentifier)
                .clientName(clientName)
                .referenceNumber(invoice.path("invoiceId").asText())
                .description(description)
                .amount(invoice.path("amount").asDouble())
                .currency(invoice.path("currency").asText("TND"))
                .status(status)
                .issueDate(issueDate)
                .dueDate(dueDate)
                .paymentDate(null)
                .consumptionDetails(null) // No consumption for subscription
                .providerSpecificData(providerData)
                .build();
    }

    /**
     * Map Netflix status to unified BillStatus
     */
    private BillStatus mapNetflixStatus(String netflixStatus) {
        return switch (netflixStatus.toLowerCase()) {
            case "PENDING", "UNPAID" -> BillStatus.PENDING;
            case "PAID" -> BillStatus.PAID;
            case "CANCELLED" -> BillStatus.CANCELLED;
            case "OVERDUE" -> BillStatus.OVERDUE;
            default -> BillStatus.PENDING;
        };
    }

    /**
     * Parse date string to LocalDate
     */
    private LocalDate parseDate(String dateStr) {
        try {
            // Simulator sends ISO format: "2024-12-15T14:30:00"
            if (dateStr != null && dateStr.contains("T")) {
                return LocalDate.parse(dateStr.substring(0, 10), DATE_FORMATTER);
            }
            return LocalDate.parse(dateStr, DATE_FORMATTER);
        } catch (Exception e) {
            log.warn("[Netflix] Error parsing date: {}", dateStr);
            return null;
        }
    }

    /**
     * Fallback method when circuit breaker opens
     */
    public List<UnifiedBillDTO> fetchBillsFallback(String clientIdentifier, Exception e) {
        log.error("[Netflix] Circuit breaker activated - fallback for: {}", clientIdentifier);
        return Collections.emptyList();
    }

    @Override
    public BillType getBillType() {
        return BillType.NETFLIX;
    }

    @Override
    public String getProviderName() {
        return PROVIDER_NAME;
    }

    @Override
    public boolean isAvailable() {
        return enabled;
    }

    @Override
    public boolean validateClientIdentifier(String identifier) {
        // Netflix uses user ID (numeric), not email in simulator
        // Accept both for flexibility
        return identifier != null &&
                (identifier.matches("\\d+") || // Numeric user ID
                        identifier.matches("^[A-Za-z0-9+_.-]+@(.+)$")); // Or email
    }
}
