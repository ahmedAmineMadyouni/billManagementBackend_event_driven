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
//import org.springframework.http.MediaType;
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
// * Adapter for SONEDE (Water) bills via GraphQL
// * Calls external simulator endpoint
// */
//@Component
//@Slf4j
//public class SonedeBillAdapter implements IBillAdapter {
//
//    private static final String PROVIDER_NAME = "SONEDE";
//    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");
//
//    @Value("${external.api.sonede.url:http://localhost:9001/graphql}")
//    private String sonedeApiUrl;
//
//    @Value("${external.api.sonede.enabled:true}")
//    private boolean enabled;
//
//    private final RestTemplate restTemplate;
//    private final ObjectMapper objectMapper;
//
//    public SonedeBillAdapter(RestTemplate restTemplate, ObjectMapper objectMapper) {
//        this.restTemplate = restTemplate;
//        this.objectMapper = objectMapper;
//    }
//
//
//    @Override
//    @CircuitBreaker(name = "sonede", fallbackMethod = "fetchBillsFallback")
//    @Retry(name = "sonede")
//    public List<UnifiedBillDTO> fetchBills(String clientIdentifier) {
//        log.info("[SONEDE] Fetching bills for client: {}", clientIdentifier);
//
//        try {
//            // GraphQL query
//            String graphQLQuery = buildGraphQLQuery(clientIdentifier);
//
//            // Call simulator endpoint
//            HttpHeaders headers = new HttpHeaders();
//            headers.setContentType(MediaType.APPLICATION_JSON);
//
//            Map<String, String> requestBody = new HashMap<>();
//            requestBody.put("query", graphQLQuery);
//
//            HttpEntity<Map<String, String>> request = new HttpEntity<>(requestBody, headers);
//
//            ResponseEntity<String> response = restTemplate.postForEntity(
//                    sonedeApiUrl,
//                    request,
//                    String.class
//            );
//
//            // Parse GraphQL response
//            List<UnifiedBillDTO> bills = parseGraphQLResponse(response.getBody(), clientIdentifier);
//
//            log.info("[SONEDE] Successfully fetched {} bills for client: {}",
//                    bills.size(), clientIdentifier);
//
//            return bills;
//
//        } catch (Exception e) {
//            log.error("[SONEDE] Error fetching bills for client: {}", clientIdentifier, e);
//            throw new RuntimeException("Failed to fetch SONEDE bills", e);
//        }
//    }
//
//    /**
//     * Build GraphQL query for SONEDE
//     */
//    private String buildGraphQLQuery(String cin) {
//        return String.format("""
//            {
//              getClientBills(cin: "%s") {
//                client {
//                  cin
//                  nom
//                  prenom
//                  contractNumber
//                }
//                factures {
//                  numeroFacture
//                  dateEmission
//                  dateEcheance
//                  montantTotal
//                  statut
//                  periode
//                  indexAncien
//                  indexNouveau
//                  consommation
//                  numeroCompteur
//                  tarifeApplique
//                  montantHT
//                  montantTVA
//                  montantTimbre
//                }
//              }
//            }
//            """, cin);
//    }
//
//    /**
//     * Parse GraphQL response and map to UnifiedBillDTO
//     */
//    private List<UnifiedBillDTO> parseGraphQLResponse(String responseBody, String clientIdentifier) {
//        List<UnifiedBillDTO> bills = new ArrayList<>();
//
//        try {
//            JsonNode root = objectMapper.readTree(responseBody);
//            JsonNode data = root.path("data").path("getClientBills");
//
//            if (data.isMissingNode()) {
//                log.warn("[SONEDE] No data found in GraphQL response");
//                return bills;
//            }
//
//            // Extract client info
//            JsonNode client = data.path("client");
//            String clientName = client.path("nom").asText() + " " + client.path("prenom").asText();
//            String contractNumber = client.path("contractNumber").asText();
//
//            // Extract bills
//            JsonNode factures = data.path("factures");
//            if (factures.isArray()) {
//                for (JsonNode facture : factures) {
//                    UnifiedBillDTO bill = mapSonedeBillToUnified(facture, clientIdentifier, clientName);
//                    bills.add(bill);
//                }
//            }
//
//        } catch (Exception e) {
//            log.error("[SONEDE] Error parsing GraphQL response", e);
//        }
//
//        return bills;
//    }
//
//    /**
//     * Map SONEDE-specific bill format to UnifiedBillDTO
//     */
//    private UnifiedBillDTO mapSonedeBillToUnified(JsonNode facture, String clientIdentifier, String clientName) {
//        // Parse dates
//        LocalDate issueDate = parseDate(facture.path("dateEmission").asText());
//        LocalDate dueDate = parseDate(facture.path("dateEcheance").asText());
//
//        // Map status (SONEDE uses: IMPAYEE, PAYEE, ANNULEE)
//        String sonedeSt = facture.path("statut").asText();
//        BillStatus status = mapSonedeStatus(sonedeSt);
//
//        // Build consumption details
//        UnifiedBillDTO.ConsumptionDetails consumption = UnifiedBillDTO.ConsumptionDetails.builder()
//                .previousReading(facture.path("indexAncien").asDouble())
//                .currentReading(facture.path("indexNouveau").asDouble())
//                .consumption(facture.path("consommation").asDouble())
//                .unit("m³")
//                .meterNumber(facture.path("numeroCompteur").asText())
//                .billingPeriod(facture.path("periode").asText())
//                .build();
//
//        // Store provider-specific data
//        Map<String, Object> providerData = new HashMap<>();
//        providerData.put("tarifeApplique", facture.path("tarifeApplique").asText());
//        providerData.put("montantHT", facture.path("montantHT").asDouble());
//        providerData.put("montantTVA", facture.path("montantTVA").asDouble());
//        providerData.put("montantTimbre", facture.path("montantTimbre").asDouble());
//        providerData.put("numeroCompteur", facture.path("numeroCompteur").asText());
//
//        return UnifiedBillDTO.builder()
//                .providerName(PROVIDER_NAME)
//                .billType(BillType.WATER)
//                .providerBillId(facture.path("numeroFacture").asText())
//                .clientIdentifier(clientIdentifier)
//                .clientName(clientName)
//                .referenceNumber(facture.path("numeroFacture").asText())
//                .description("Facture d'eau - " + facture.path("periode").asText())
//                .amount(facture.path("montantTotal").asDouble())
//                .currency("TND")
//                .status(status)
//                .issueDate(issueDate)
//                .dueDate(dueDate)
//                .consumptionDetails(consumption)
//                .providerSpecificData(providerData)
//                .build();
//    }
//
//    /**
//     * Map SONEDE status to unified BillStatus
//     */
//    private BillStatus mapSonedeStatus(String sonedeStatus) {
//        return switch (sonedeStatus.toUpperCase()) {
//            case "IMPAYEE" -> BillStatus.PENDING;
//            case "PAYEE" -> BillStatus.PAID;
//            case "ANNULEE" -> BillStatus.CANCELLED;
//            case "EN_RETARD" -> BillStatus.OVERDUE;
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
//            log.warn("[SONEDE] Error parsing date: {}", dateStr);
//            return null;
//        }
//    }
//
//    /**
//     * Fallback method when circuit breaker opens
//     */
//    public List<UnifiedBillDTO> fetchBillsFallback(String clientIdentifier, Exception e) {
//        log.error("[SONEDE] Circuit breaker activated - fallback for client: {}", clientIdentifier);
//        return Collections.emptyList();
//    }
//
//    @Override
//    public BillType getBillType() {
//        return BillType.WATER;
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
//        // CIN validation: 8 digits
//        return identifier != null && identifier.matches("\\d{8}");
//    }
//}
