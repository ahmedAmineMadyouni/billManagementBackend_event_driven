//package tn.iteam.billsyncworker.adapter.impl;
//
//import com.fasterxml.jackson.databind.ObjectMapper;
//import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
//import io.github.resilience4j.retry.annotation.Retry;
//import lombok.extern.slf4j.Slf4j;
//import org.springframework.beans.factory.annotation.Value;
//import org.springframework.stereotype.Component;
//import org.springframework.ws.client.core.WebServiceTemplate;
//import tn.iteam.billsyncworker.adapter.IBillAdapter;
//import tn.iteam.billsyncworker.dto.soap.GetCustomerBillsRequest;
//import tn.iteam.billsyncworker.dto.soap.GetCustomerBillsResponse;
//import tn.iteam.common.dto.UnifiedBillDTO;
//import tn.iteam.common.model.BillStatus;
//import tn.iteam.common.model.BillType;
//
//import javax.xml.datatype.XMLGregorianCalendar;
//import java.time.LocalDate;
//import java.time.format.DateTimeFormatter;
//import java.util.*;
//
///**
// * Adapter for Tunisie Telecom bills via SOAP Web Service
// * Calls external simulator SOAP endpoint
// */
//@Component
//@Slf4j
//public class TunisieTelecomBillAdapter implements IBillAdapter {
//
//    private static final String PROVIDER_NAME = "TUNISIE_TELECOM";
//    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");
//
//    @Value("${external.api.tunisie_telecom.url:http://localhost:9000/soap/tunisie/billing}")
//    private String soapEndpointUrl;
//
//    @Value("${external.api.tunisie_telecom.wsdl:http://localhost:9000/soap/tunisieTelecomBilling}")
//    private String wsdlUrl;
//
//    @Value("${external.api.tunisie_telecom.enabled:true}")
//    private boolean enabled;
//
//    private final WebServiceTemplate webServiceTemplate;
//    private final ObjectMapper objectMapper;
//
//    public TunisieTelecomBillAdapter(WebServiceTemplate webServiceTemplate, ObjectMapper objectMapper) {
//        this.webServiceTemplate = webServiceTemplate;
//        this.objectMapper = objectMapper;
//    }
//
//    @Override
//    @CircuitBreaker(name = "tunisie_telecom", fallbackMethod = "fetchBillsFallback")
//    @Retry(name = "tunisie_telecom")
//    public List<UnifiedBillDTO> fetchBills(String clientIdentifier) {
//        log.info("[TUNISIE_TELECOM] Fetching bills for customer: {}", clientIdentifier);
//
//        try {
//            // Prepare SOAP request
//            GetCustomerBillsRequest request = new GetCustomerBillsRequest();
//            request.setCustomerId(Long.parseLong(clientIdentifier));
//
//            // Call SOAP endpoint
//            GetCustomerBillsResponse response = (GetCustomerBillsResponse) webServiceTemplate
//                    .marshalSendAndReceive(soapEndpointUrl, request);
//
//            // Map SOAP response to UnifiedBillDTO
//            List<UnifiedBillDTO> bills = mapSoapResponseToUnified(response, clientIdentifier);
//
//            log.info("[TUNISIE_TELECOM] Successfully fetched {} bills for customer: {}",
//                    bills.size(), clientIdentifier);
//
//            return bills;
//
//        } catch (Exception e) {
//            log.error("[TUNISIE_TELECOM] Error fetching bills for customer: {}", clientIdentifier, e);
//            throw new RuntimeException("Failed to fetch Tunisie Telecom bills", e);
//        }
//    }
//
//    @Override
//    public boolean validateClientIdentifier(String identifier) {
//        // Tunisie Telecom uses customer ID (numeric)
//        return identifier != null && identifier.matches("\\d+");
//    }
//
//    @Override
//    public boolean isAvailable() {
//        return enabled;
//    }
//
//    @Override
//    public String getProviderName() {
//        return PROVIDER_NAME;
//    }
//
//    @Override
//    public BillType getBillType() {
//        return BillType.PHONE;
//    }
//
//
//    /**
//     * Map SOAP response to UnifiedBillDTO list
//     */
//    private List<UnifiedBillDTO> mapSoapResponseToUnified(GetCustomerBillsResponse response, String clientIdentifier) {
//        List<UnifiedBillDTO> bills = new ArrayList<>();
//
//        if (response == null || response.getBills() == null) {
//            return bills;
//        }
//
//        for (SoapBill soapBill : response.getBills()) {
//            UnifiedBillDTO bill = mapSoapBillToUnified(soapBill, clientIdentifier);
//            bills.add(bill);
//        }
//
//        return bills;
//    }
//
//    /**
//     * Map individual SOAP bill to UnifiedBillDTO
//     */
//    private UnifiedBillDTO mapSoapBillToUnified(SoapBill soapBill, String clientIdentifier) {
//        // Parse dates from XMLGregorianCalendar
//        LocalDate issueDate = convertToLocalDate(soapBill.getIssueDate());
//        LocalDate dueDate = convertToLocalDate(soapBill.getDueDate());
//        LocalDate paymentDate = convertToLocalDate(soapBill.getPaymentDate());
//
//        // Map status
//        BillStatus status = mapTunisieTelecomStatus(soapBill.getStatus());
//
//        // Build consumption details (telecom uses minutes/data)
//        UnifiedBillDTO.ConsumptionDetails consumption = UnifiedBillDTO.ConsumptionDetails.builder()
//                .consumption(getConsumptionFromDescription(soapBill.getDescription()))
//                .unit("minutes/data")
//                .billingPeriod(extractBillingPeriod(soapBill.getDescription()))
//                .build();
//
//        // Store provider-specific data
//        Map<String, Object> providerData = new HashMap<>();
//        providerData.put("accountNumber", soapBill.getAccountNumber());
//        providerData.put("billId", soapBill.getBillId());
//        providerData.put("currency", soapBill.getCurrency());
//        providerData.put("telecomService", extractServiceType(soapBill.getDescription()));
//        providerData.put("phoneNumber", extractPhoneNumber(soapBill.getDescription()));
//
//        return UnifiedBillDTO.builder()
//                .providerName(PROVIDER_NAME)
//                .billType(BillType.PHONE)
//                .providerBillId(soapBill.getBillId())
//                .clientIdentifier(clientIdentifier)
//                .clientName("Tunisie Telecom Customer") // Could be enhanced with customer lookup
//                .referenceNumber(soapBill.getAccountNumber())
//                .description(soapBill.getDescription())
//                .amount(soapBill.getAmount())
//                .currency(soapBill.getCurrency() != null ? soapBill.getCurrency() : "TND")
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
//     * Map Tunisie Telecom status to unified BillStatus
//     */
//    private BillStatus mapTunisieTelecomStatus(String tunisieStatus) {
//        if (tunisieStatus == null) {
//            return BillStatus.PENDING;
//        }
//
//        return switch (tunisieStatus.toUpperCase()) {
//            case "PAID", "PAYE" -> BillStatus.PAID;
//            case "UNPAID", "NON_PAYE" -> BillStatus.PENDING;
//            case "CANCELLED", "ANNULE" -> BillStatus.CANCELLED;
//            case "OVERDUE", "EN_RETARD" -> BillStatus.OVERDUE;
//            case "PENDING", "EN_ATTENTE" -> BillStatus.PENDING;
//            default -> BillStatus.PENDING;
//        };
//    }
//
//    /**
//     * Convert XMLGregorianCalendar to LocalDate
//     */
//    private LocalDate convertToLocalDate(XMLGregorianCalendar xmlCalendar) {
//        if (xmlCalendar == null) {
//            return null;
//        }
//
//        try {
//            return LocalDate.of(
//                    xmlCalendar.getYear(),
//                    xmlCalendar.getMonth(),
//                    xmlCalendar.getDay()
//            );
//        } catch (Exception e) {
//            log.warn("[TUNISIE_TELECOM] Error converting XML date", e);
//            return null;
//        }
//    }
//
//    /**
//     * Helper methods to extract information from description
//     */
//    private double getConsumptionFromDescription(String description) {
//        if (description == null) return 0.0;
//
//        // Extract consumption from description (e.g., "Mobile Plan - 500 minutes")
//        if (description.contains("minutes")) {
//            String[] parts = description.split(" ");
//            for (int i = 0; i < parts.length; i++) {
//                if (parts[i].equals("minutes") && i > 0) {
//                    try {
//                        return Double.parseDouble(parts[i - 1]);
//                    } catch (NumberFormatException e) {
//                        return 0.0;
//                    }
//                }
//            }
//        }
//        return 0.0;
//    }
//
//    private String extractBillingPeriod(String description) {
//        if (description == null) return "Monthly";
//
//        // Extract billing period (e.g., "December 2024")
//        if (description.contains("-")) {
//            String[] parts = description.split("-");
//            if (parts.length > 1) {
//                return parts[parts.length - 1].trim();
//            }
//        }
//        return "Monthly";
//    }
//
//    private String extractServiceType(String description) {
//        if (description == null) return "Mobile";
//
//        if (description.contains("Mobile")) return "Mobile";
//        if (description.contains("Internet")) return "Internet";
//        if (description.contains("Landline")) return "Landline";
//        return "Telecom";
//    }
//
//    private String extractPhoneNumber(String description) {
//        if (description == null) return "";
//
//        // Extract phone number pattern (e.g., contains 8 digits)
//        String[] words = description.split(" ");
//        for (String word : words) {
//            if (word.matches("\\d{8}")) {
//                return word;
//            }
//        }
//        return "";
//    }
//
//    /**
//     * Fallback method when circuit breaker opens
//     */
//    public List<UnifiedBillDTO> fetchBillsFallback(String clientIdentifier, Exception e) {
//        log.error("[TUNISIE_TELECOM] Circuit breaker activated - fallback for customer: {}", clientIdentifier);
//        return Collections.emptyList();
//    }
//}
