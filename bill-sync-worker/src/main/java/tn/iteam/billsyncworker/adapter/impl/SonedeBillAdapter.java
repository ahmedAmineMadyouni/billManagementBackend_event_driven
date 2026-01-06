package tn.iteam.billsyncworker.adapter.impl;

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
import tn.iteam.billsyncworker.adapter.IBillAdapter;
import tn.iteam.common.dto.UnifiedBillDTO;
import tn.iteam.common.model.BillStatus;
import tn.iteam.common.model.BillType;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Adapter for SONEDE (Water) bills via GraphQL
 * Calls external simulator endpoint
 */
@Component
@Slf4j
public class SonedeBillAdapter implements IBillAdapter {

    private static final String PROVIDER_NAME = "SONEDE";
    private static final DateTimeFormatter ISO_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    @Value("${external.api.sonede.url:http://localhost:9001/graphql}")
    private String sonedeApiUrl;

    @Value("${external.api.sonede.enabled:true}")
    private boolean enabled;

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    public SonedeBillAdapter(RestTemplate restTemplate, ObjectMapper objectMapper) {
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
    }


    @Override
    @CircuitBreaker(name = "sonede", fallbackMethod = "fetchBillsFallback")
    @Retry(name = "sonede")
    public List<UnifiedBillDTO> fetchBills(String clientIdentifier) {
        log.info("[SONEDE] Fetching bills for client: {}", clientIdentifier);

        try {

            // Parse CIN/clientIdentifier as clientId
            // The simulator expects clientId (Long), not CIN
            Long clientId = parseClientId(clientIdentifier);

            // GraphQL query
            String graphQLQuery = buildGraphQLQuery(clientId);// AccountNumber

            // Call simulator endpoint
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);

            Map<String, String> requestBody = new HashMap<>();
            requestBody.put("query", graphQLQuery);

            HttpEntity<Map<String, String>> request = new HttpEntity<>(requestBody, headers);

            ResponseEntity<String> response = restTemplate.postForEntity(
                    sonedeApiUrl,
                    request,
                    String.class
            );

            // Parse GraphQL response
            List<UnifiedBillDTO> bills = parseGraphQLResponse(response.getBody(), clientIdentifier);

            log.info("[SONEDE] Successfully fetched {} bills for client: {}",
                    bills.size(), clientIdentifier);

            return bills;

        } catch (NumberFormatException e) {
            log.error("[SONEDE] Invalid client identifier format: {}", maskIdentifier(clientIdentifier), e);
            throw new IllegalArgumentException("Client identifier must be a valid number", e);
        } catch (Exception e) {
            log.error("[SONEDE] Error fetching bills for client: {}", maskIdentifier(clientIdentifier), e);
            throw new RuntimeException("Failed to fetch SONEDE bills", e);
        }
    }

    /**
     * Build GraphQL query matching simulator's schema
     * Query name: getBills
     * Parameter: clientId (Int!)
     */
    private String buildGraphQLQuery(Long clientId) {
        return String.format("""
            query {
              getBills(clientId: %d) {
                bills {
                  id
                  externalBillId
                  accountNumber
                  description
                  amount
                  currency
                  status
                  issueDate
                  dueDate
                  paymentDate
                  consumption {
                    currentReading
                    previousReading
                    consumption
                    unit
                    meterNumber
                    billingPeriod
                  }
                }
                totalCount
                retrievedAt
              }
            }
            """, clientId);
    }

    /**
     * Parse GraphQL response with correct structure
     * Response path: data.getBills.bills[]
     */
    private List<UnifiedBillDTO> parseGraphQLResponse(String responseBody, String clientIdentifier) {
        List<UnifiedBillDTO> bills = new ArrayList<>();

        try {
            JsonNode root = objectMapper.readTree(responseBody);

            // Check for GraphQL errors
            if (root.has("errors")) {
                JsonNode errors = root.path("errors");
                log.error("[SONEDE] GraphQL errors in response: {}", errors);
                return bills;
            }

            JsonNode data = root.path("data").path("getBills");

            if (data.isMissingNode()) {
                log.warn("[SONEDE] No data found in GraphQL response");
                return bills;
            }

            // Extract bills array
            JsonNode billsArray = data.path("bills");
            int totalCount = data.path("totalCount").asInt(0);

            log.debug("[SONEDE] Response contains {} bills (totalCount: {})",
                    billsArray.size(), totalCount);

            if (billsArray.isArray()) {
                for (JsonNode bill : billsArray) {
                    try {
                        UnifiedBillDTO unifiedBill = mapSonedeBillToUnified(bill, clientIdentifier);
                        bills.add(unifiedBill);
                    } catch (Exception e) {
                        log.error("[SONEDE] Error mapping bill: {}", bill.path("externalBillId").asText(), e);
                    }
                }
            }

        } catch (Exception e) {
            log.error("[SONEDE] Error parsing GraphQL response", e);
        }

        return bills;
    }

    /**
     * Map SONEDE-specific bill format to UnifiedBillDTO
     */
    private UnifiedBillDTO mapSonedeBillToUnified(JsonNode bill, String clientIdentifier) {
        // Parse dates (ISO format from simulator)
        LocalDate issueDate = parseIsoDate(bill.path("issueDate").asText());
        LocalDate dueDate = parseIsoDate(bill.path("dueDate").asText());
        LocalDate paymentDate = bill.has("paymentDate") && !bill.path("paymentDate").isNull()
                ? parseIsoDate(bill.path("paymentDate").asText())
                : null;

        // Map status
        String statusStr = bill.path("status").asText();
        BillStatus status = mapSonedeStatus(statusStr);

        // Build consumption details if present
        UnifiedBillDTO.ConsumptionDetails consumption = null;
        JsonNode consumptionNode = bill.path("consumption");
        if (!consumptionNode.isMissingNode() && !consumptionNode.isNull()) {
            consumption = UnifiedBillDTO.ConsumptionDetails.builder()
                    .previousReading(consumptionNode.path("previousReading").asDouble(0.0))
                    .currentReading(consumptionNode.path("currentReading").asDouble(0.0))
                    .consumption(consumptionNode.path("consumption").asDouble(0.0))
                    .unit(consumptionNode.path("unit").asText("m³"))
                    .meterNumber(consumptionNode.path("meterNumber").asText())
                    .billingPeriod(consumptionNode.path("billingPeriod").asText())
                    .build();
        }

        // Store provider-specific data
        Map<String, Object> providerData = new HashMap<>();
        providerData.put("id", bill.path("id").asText());
        providerData.put("externalBillId", bill.path("externalBillId").asText());
        providerData.put("accountNumber", bill.path("accountNumber").asText());
        if (consumption != null) {
            providerData.put("consumption", consumption.getConsumption());
            providerData.put("meterNumber", consumption.getMeterNumber());
            providerData.put("billingPeriod", consumption.getBillingPeriod());
        }

        return UnifiedBillDTO.builder()
                .providerName(PROVIDER_NAME)
                .billType(BillType.WATER)
                .providerBillId(bill.path("externalBillId").asText())
                .clientIdentifier(clientIdentifier)
                .clientName(null) // Not provided in simulator response
                .referenceNumber(bill.path("externalBillId").asText())
                .description(bill.path("description").asText("SONEDE Water Bill"))
                .amount(bill.path("amount").asDouble())
                .currency(bill.path("currency").asText("TND"))
                .status(status)
                .issueDate(issueDate)
                .dueDate(dueDate)
                .paymentDate(paymentDate)
                .consumptionDetails(consumption)
                .providerSpecificData(providerData)
                .build();
    }

    /**
     * Map SONEDE status to unified BillStatus
     */
    private BillStatus mapSonedeStatus(String sonedeStatus) {
        if (sonedeStatus == null) {
            return BillStatus.PENDING;
        }

        return switch (sonedeStatus.toUpperCase()) {
            case "UNPAID", "PENDING", "PENDING_PAYMENT" -> BillStatus.PENDING;
            case "PAID" -> BillStatus.PAID;
            case "OVERDUE" -> BillStatus.OVERDUE;
            case "CANCELLED" -> BillStatus.CANCELLED;
            default -> {
                log.warn("[SONEDE] Unknown status: {}, defaulting to PENDING", sonedeStatus);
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
            log.warn("[SONEDE] Error parsing date: {}", dateStr);
            return null;
        }
    }

    /**
     * Parse client identifier to clientId
     * Can be CIN (8 digits) or direct clientId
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
        log.error("[SONEDE] Circuit breaker activated - fallback for client: {}",
                maskIdentifier(clientIdentifier), e);
        return Collections.emptyList();
    }

    @Override
    public BillType getBillType() {
        return BillType.WATER;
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
        // Accept numeric identifier (CIN or clientId)
        return identifier != null && identifier.matches("\\d+");
    }
}
