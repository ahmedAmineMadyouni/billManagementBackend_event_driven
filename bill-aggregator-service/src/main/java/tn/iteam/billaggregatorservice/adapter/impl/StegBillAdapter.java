//package tn.iteam.billaggregatorservice.adapter.impl;
//
//import com.fasterxml.jackson.databind.JsonNode;
//import com.fasterxml.jackson.databind.ObjectMapper;
//import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
//import io.github.resilience4j.retry.annotation.Retry;
//import lombok.extern.slf4j.Slf4j;
//import org.springframework.beans.factory.annotation.Value;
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
// * Adapter for STEG (Electricity) bills via REST API
// * Calls external simulator endpoint
// */
//@Component
//@Slf4j
//public class StegBillAdapter implements IBillAdapter {
//
//    private static final String PROVIDER_NAME = "STEG";
//    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");
//
//    @Value("${external.api.steg.url:http://localhost:9002/api/steg/factures}")
//    private String stegApiUrl;
//
//    @Value("${external.api.steg.enabled:true}")
//    private boolean enabled;
//
//    private final RestTemplate restTemplate;
//    private final ObjectMapper objectMapper;
//
//    public StegBillAdapter(RestTemplate restTemplate, ObjectMapper objectMapper) {
//        this.restTemplate = restTemplate;
//        this.objectMapper = objectMapper;
//    }
//
//    @Override
//    @CircuitBreaker(name = "steg", fallbackMethod = "fetchBillsFallback")
//    @Retry(name = "steg")
//    public List<UnifiedBillDTO> fetchBills(String clientIdentifier) {
//        log.info("[STEG] Fetching bills for contract: {}", clientIdentifier);
//
//        try {
//            // Call REST endpoint
//            String url = stegApiUrl + "/" + clientIdentifier;
//            ResponseEntity<String> response = restTemplate.getForEntity(url, String.class);
//
//            // Parse REST response
//            List<UnifiedBillDTO> bills = parseRestResponse(response.getBody(), clientIdentifier);
//
//            log.info("[STEG] Successfully fetched {} bills for contract: {}",
//                    bills.size(), clientIdentifier);
//
//            return bills;
//
//        } catch (Exception e) {
//            log.error("[STEG] Error fetching bills for contract: {}", clientIdentifier, e);
//            throw new RuntimeException("Failed to fetch STEG bills", e);
//        }
//    }
//
//    /**
//     * Parse STEG REST response and map to UnifiedBillDTO
//     */
//    private List<UnifiedBillDTO> parseRestResponse(String responseBody, String clientIdentifier) {
//        List<UnifiedBillDTO> bills = new ArrayList<>();
//
//        try {
//            JsonNode root = objectMapper.readTree(responseBody);
//
//            // STEG response format:
//            // {
//            //   "numeroContrat": "123456789",
//            //   "nomAbonne": "Ahmed Ben Ali",
//            //   "adresse": "...",
//            //   "factures": [...]
//            // }
//
//            String clientName = root.path("nomAbonne").asText();
//            JsonNode factures = root.path("factures");
//
//            if (factures.isArray()) {
//                for (JsonNode facture : factures) {
//                    UnifiedBillDTO bill = mapStegBillToUnified(facture, clientIdentifier, clientName);
//                    bills.add(bill);
//                }
//            }
//
//        } catch (Exception e) {
//            log.error("[STEG] Error parsing REST response", e);
//        }
//
//        return bills;
//    }
//
//    /**
//     * Map STEG-specific bill format to UnifiedBillDTO
//     */
//    private UnifiedBillDTO mapStegBillToUnified(JsonNode facture, String clientIdentifier, String clientName) {
//        // Parse dates
//        LocalDate issueDate = parseDate(facture.path("dateFacture").asText());
//        LocalDate dueDate = parseDate(facture.path("dateLimite").asText());
//        LocalDate paymentDate = facture.has("datePaiement")
//                ? parseDate(facture.path("datePaiement").asText())
//                : null;
//
//        // Map status (STEG uses: NON_PAYEE, PAYEE, SUSPENDUE)
//        String stegStatus = facture.path("etat").asText();
//        BillStatus status = mapStegStatus(stegStatus);
//
//        // Build consumption details
//        UnifiedBillDTO.ConsumptionDetails consumption = UnifiedBillDTO.ConsumptionDetails.builder()
//                .previousReading(facture.path("indexPrecedent").asDouble())
//                .currentReading(facture.path("indexActuel").asDouble())
//                .consumption(facture.path("consommationKWh").asDouble())
//                .unit("kWh")
//                .meterNumber(facture.path("numeroCompteur").asText())
//                .billingPeriod(facture.path("periodeFacturation").asText())
//                .build();
//
//        // Store provider-specific data
//        Map<String, Object> providerData = new HashMap<>();
//        providerData.put("puissanceSouscrite", facture.path("puissanceSouscrite").asInt());
//        providerData.put("optionTarifaire", facture.path("optionTarifaire").asText());
//        providerData.put("montantConsommation", facture.path("montantConsommation").asDouble());
//        providerData.put("montantRedevance", facture.path("montantRedevance").asDouble());
//        providerData.put("montantTVA", facture.path("montantTVA").asDouble());
//        providerData.put("montantTCL", facture.path("montantTCL").asDouble());
//        providerData.put("numeroCompteur", facture.path("numeroCompteur").asText());
//
//        return UnifiedBillDTO.builder()
//                .providerName(PROVIDER_NAME)
//                .billType(BillType.ELECTRICITY)
//                .providerBillId(facture.path("referenceFacture").asText())
//                .clientIdentifier(clientIdentifier)
//                .clientName(clientName)
//                .referenceNumber(facture.path("referenceFacture").asText())
//                .description("Facture d'électricité - " + facture.path("periodeFacturation").asText())
//                .amount(facture.path("montantTotal").asDouble())
//                .currency("TND")
//                .status(status)
//                .issueDate(issueDate)
//                .dueDate(dueDate)
//                .paymentDate(paymentDate)
//                .consumptionDetails(consumption)
//                .providerSpecificData(providerData)
//                .build();
//    }
//
//    /**
//     * Map STEG status to unified BillStatus
//     */
//    private BillStatus mapStegStatus(String stegStatus) {
//        return switch (stegStatus.toUpperCase()) {
//            case "NON_PAYEE", "EN_ATTENTE" -> BillStatus.PENDING;
//            case "PAYEE", "REGLEE" -> BillStatus.PAID;
//            case "SUSPENDUE", "ANNULEE" -> BillStatus.CANCELLED;
//            case "EXPIREE", "EN_RETARD" -> BillStatus.OVERDUE;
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
//            log.warn("[STEG] Error parsing date: {}", dateStr);
//            return null;
//        }
//    }
//
//    /**
//     * Fallback method when circuit breaker opens
//     */
//    public List<UnifiedBillDTO> fetchBillsFallback(String clientIdentifier, Exception e) {
//        log.error("[STEG] Circuit breaker activated - fallback for contract: {}", clientIdentifier);
//        return Collections.emptyList();
//    }
//
//    @Override
//    public BillType getBillType() {
//        return BillType.ELECTRICITY;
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
//        // Contract number validation: 9 digits
//        return identifier != null && identifier.matches("\\d{9}");
//    }
//}
