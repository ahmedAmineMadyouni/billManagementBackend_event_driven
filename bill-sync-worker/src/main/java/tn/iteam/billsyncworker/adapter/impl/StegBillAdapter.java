package tn.iteam.billsyncworker.adapter.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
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
 * Adapter for STEG (Electricity) bills via REST API
 * Calls external simulator endpoint
 */
@Component
@Slf4j
public class StegBillAdapter implements IBillAdapter {

    private static final String PROVIDER_NAME = "STEG";
    private static final DateTimeFormatter ISO_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    @Value("${external.api.steg.url:http://localhost:9002/steg/api/v1}")
    private String stegApiUrl;

    @Value("${external.api.steg.enabled:true}")
    private boolean enabled;

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    public StegBillAdapter(RestTemplate restTemplate, ObjectMapper objectMapper) {
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    @CircuitBreaker(name = "steg", fallbackMethod = "fetchBillsFallback")
    @Retry(name = "steg")
    public List<UnifiedBillDTO> fetchBills(String clientIdentifier) {
        log.info("[STEG] Fetching bills for client: {}", maskIdentifier(clientIdentifier));

        try {
            // Parse contract number as clientId
            Long clientId = parseClientId(clientIdentifier);

            // Build correct URL: /steg/api/v1/customers/{clientId}/bills
            String url = stegApiUrl + "/customers/" + clientId + "/bills";

            log.debug("[STEG] Calling endpoint: {}", url);

            ResponseEntity<String> response = restTemplate.getForEntity(url, String.class);

            // Parse REST response
            List<UnifiedBillDTO> bills = parseRestResponse(response.getBody(), clientIdentifier);

            log.info("[STEG] Successfully fetched {} bills for client: {}",
                    bills.size(), maskIdentifier(clientIdentifier));

            return bills;

        } catch (NumberFormatException e) {
            log.error("[STEG] Invalid client identifier format: {}", maskIdentifier(clientIdentifier), e);
            throw new IllegalArgumentException("Client identifier must be a valid number", e);
        } catch (Exception e) {
            log.error("[STEG] Error fetching bills for client: {}", maskIdentifier(clientIdentifier), e);
            throw new RuntimeException("Failed to fetch STEG bills", e);
        }
    }

    /**
     * Parse STEG REST response and map to UnifiedBillDTO
     */
    private List<UnifiedBillDTO> parseRestResponse(String responseBody, String clientIdentifier) {
        List<UnifiedBillDTO> bills = new ArrayList<>();

        try {
            JsonNode root = objectMapper.readTree(responseBody);

            // Check success flag
            boolean success = root.path("success").asBoolean(false);
            if (!success) {
                log.warn("[STEG] API returned success=false");
                return bills;
            }

            String customerAccountNumber = root.path("customerAccountNumber").asText();
            int totalBills = root.path("totalBills").asInt(0);
            double totalAmount = root.path("totalAmount").asDouble(0.0);

            log.debug("[STEG] Response metadata - Account: {}, Total Bills: {}, Total Amount: {}",
                    customerAccountNumber, totalBills, totalAmount);

            JsonNode billsArray = root.path("bills");

            if (billsArray.isArray()) {
                for (JsonNode bill : billsArray) {
                    try {
                        UnifiedBillDTO unifiedBill = mapStegBillToUnified(
                                bill,
                                clientIdentifier,
                                "STEG Customer MOCK name"
                        );
                        bills.add(unifiedBill);
                    } catch (Exception e) {
                        log.error("[STEG] Error mapping bill: {}", bill.path("billId").asText(), e);
                    }
                }
            }

        } catch (Exception e) {
            log.error("[STEG] Error parsing REST response", e);
        }

        return bills;
    }


    /**
     * Map STEG-specific bill format to UnifiedBillDTO
     */
    private UnifiedBillDTO mapStegBillToUnified(JsonNode bill, String clientIdentifier, String clientName) {
        // Parse dates
        LocalDate issueDate = parseIsoDate(bill.path("issueDate").asText());
        LocalDate dueDate = parseIsoDate(bill.path("dueDate").asText());

        // Map status
        String statusStr = bill.path("status").asText();
        BillStatus status = mapStegStatus(statusStr);

        // Build consumption details
        UnifiedBillDTO.ConsumptionDetails consumption = null;

        // Check if consumption data is present
        if (bill.has("currentReading") || bill.has("previousReading") || bill.has("consumption")) {
            consumption = UnifiedBillDTO.ConsumptionDetails.builder()
                    .previousReading(bill.path("previousReading").asDouble(0.0))
                    .currentReading(bill.path("currentReading").asDouble(0.0))
                    .consumption(bill.path("consumption").asDouble(0.0))
                    .unit(bill.path("consumptionUnit").asText("kWh"))
                    .meterNumber(bill.path("meterNumber").asText())
                    .billingPeriod(null) // Not provided by simulator
                    .build();
        }

        // Store provider-specific data
        Map<String, Object> providerData = new HashMap<>();
        providerData.put("billId", bill.path("billId").asText());
        providerData.put("accountNumber", bill.path("accountNumber").asText());
        providerData.put("meterNumber", bill.path("meterNumber").asText());
        providerData.put("consumptionUnit", bill.path("consumptionUnit").asText());
        if (consumption != null) {
            providerData.put("consumption", consumption.getConsumption());
            providerData.put("currentReading", consumption.getCurrentReading());
            providerData.put("previousReading", consumption.getPreviousReading());
        }

        return UnifiedBillDTO.builder()
                .providerName(PROVIDER_NAME)
                .billType(BillType.ELECTRICITY)
                .providerBillId(bill.path("billId").asText())
                .clientIdentifier(clientIdentifier)
                .clientName(clientName)
                .referenceNumber(bill.path("accountNumber").asText())
                .description("Electricity Bill")
                .amount(bill.path("amount").asDouble())
                .currency(bill.path("currency").asText("TND"))
                .status(status)
                .issueDate(issueDate)
                .dueDate(dueDate)
                .paymentDate(null)
                .consumptionDetails(consumption)
                .providerSpecificData(providerData)
                .build();
    }

    /**
     * Map STEG status to unified BillStatus
     */
    private BillStatus mapStegStatus(String stegStatus) {
        if (stegStatus == null) {
            return BillStatus.PENDING;
        }

        return switch (stegStatus.toUpperCase()) {
            case "UNPAID", "PENDING", "PENDING_PAYMENT" -> BillStatus.PENDING;
            case "PAID" -> BillStatus.PAID;
            case "OVERDUE" -> BillStatus.OVERDUE;
            case "CANCELLED" -> BillStatus.CANCELLED;
            default -> {
                log.warn("[STEG] Unknown status: {}, defaulting to PENDING", stegStatus);
                yield BillStatus.PENDING;
            }
        };
    }

    /**
     * Parse date string to LocalDate
     */
    private LocalDate parseIsoDate(String dateStr) {
        if (dateStr == null || dateStr.isEmpty() || "null".equals(dateStr)) {
            return null;
        }

        try {
            return LocalDateTime.parse(dateStr, ISO_FORMATTER).toLocalDate();
        } catch (Exception e) {
            log.warn("[STEG] Error parsing date: {}", dateStr);
            return null;
        }
    }

    /**
     * Parse client identifier to clientId
     */
    private Long parseClientId(String clientIdentifier) {
        try {
            return Long.parseLong(clientIdentifier);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(
                    "Invalid client identifier format. Expected numeric value: " + maskIdentifier(clientIdentifier)
            );
        }
    }

    /**
     * Mask sensitive identifier for logging
     */
    private String maskIdentifier(String identifier) {
        if (identifier == null || identifier.length() < 4) {
            return "***";
        }
        return identifier.substring(0, 2) + "***" + identifier.substring(identifier.length() - 2);
    }

    /**
     * Fallback method when circuit breaker opens
     */
    public List<UnifiedBillDTO> fetchBillsFallback(String clientIdentifier, Exception e) {
        log.error("[STEG] Circuit breaker activated - fallback for client: {}",
                maskIdentifier(clientIdentifier), e);
        return Collections.emptyList();
    }

    @Override
    public BillType getBillType() {
        return BillType.ELECTRICITY;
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
        // Accept numeric identifier (contract number or clientId)
        return identifier != null && identifier.matches("\\d+");
    }
}
