//package tn.iteam.billaggregatorservice.adapter.impl;
//
//import com.fasterxml.jackson.databind.JsonNode;
//import com.fasterxml.jackson.databind.ObjectMapper;
//import lombok.extern.slf4j.Slf4j;
//import org.springframework.beans.factory.annotation.Value;
//import org.springframework.scheduling.annotation.Async;
//import org.springframework.stereotype.Component;
//import org.springframework.web.client.RestTemplate;
//import tn.iteam.billaggregatorservice.adapter.BillAdapter;
//import tn.iteam.common.dto.StandardizedBillResponse;
//import tn.iteam.common.model.BillType;
//
//import java.time.LocalDateTime;
//import java.util.ArrayList;
//import java.util.HashMap;
//import java.util.List;
//import java.util.Map;
//import java.util.concurrent.CompletableFuture;
//
//@Slf4j
//@Component
//public class ElectricityBillAdapter implements BillAdapter {
//
//    private final RestTemplate restTemplate;
//    private final ObjectMapper objectMapper;
//
//    @Value("${external.api.electricity.url:http://electricity-api.example.com}")
//    private String electricityApiUrl;
//
//    @Value("${external.api.electricity.enabled:true}")
//    private boolean enabled;
//
//    public ElectricityBillAdapter(RestTemplate restTemplate, ObjectMapper objectMapper) {
//        this.restTemplate = restTemplate;
//        this.objectMapper = objectMapper;
//    }
//
//    @Override
//    @Async
//    public CompletableFuture<StandardizedBillResponse> fetchBills(String clientId) {
//        log.info("Fetching electricity bills for client: {}", clientId);
//
//        try {
//            String url = electricityApiUrl + "/bills/" + clientId;
//            String response = restTemplate.getForObject(url, String.class);
//            StandardizedBillResponse standardized = standardizeResponse(response, clientId);
//
//            log.info("Successfully fetched {} electricity bills",
//                    standardized.getBills().size());
//
//            return CompletableFuture.completedFuture(standardized);
//
//        } catch (Exception e) {
//            log.error("Error fetching electricity bills", e);
//            return CompletableFuture.completedFuture(createEmptyResponse(clientId));
//        }
//    }
//
//    private StandardizedBillResponse standardizeResponse(String rawResponse, String clientId) {
//        try {
//            JsonNode root = objectMapper.readTree(rawResponse);
//            List<StandardizedBillResponse.BillInfo> bills = new ArrayList<>();
//            double totalUnpaid = 0.0;
//            double totalPaid = 0.0;
//
//            JsonNode invoices = root.get("invoices");
//            if (invoices != null && invoices.isArray()) {
//                for (JsonNode invoice : invoices) {
//                    double amount = invoice.get("totalAmount").asDouble();
//                    String status = invoice.get("paymentStatus").asText();
//
//                    StandardizedBillResponse.BillInfo bill = StandardizedBillResponse.BillInfo.builder()
//                            .billId(invoice.get("invoiceNumber").asText())
//                            .description("Electricity Bill - " + invoice.get("billingPeriod").asText())
//                            .amount(amount)
//                            .dueDate(invoice.get("paymentDueDate").asText())
//                            .status(mapStatus(status))
//                            .paymentDate(invoice.has("paidOn") ? invoice.get("paidOn").asText() : null)
//                            .additionalInfo(extractElectricityInfo(invoice))
//                            .build();
//
//                    bills.add(bill);
//
//                    if ("PENDING".equals(bill.getStatus())) {
//                        totalUnpaid += amount;
//                    } else if ("PAID".equals(bill.getStatus())) {
//                        totalPaid += amount;
//                    }
//                }
//            }
//
//            return StandardizedBillResponse.builder()
//                    .client(StandardizedBillResponse.ClientInfo.builder()
//                            .id(clientId)
//                            .name(root.path("customerName").asText())
//                            .email(root.path("email").asText())
//                            .build())
//                    .billType(BillType.ELECTRICITY.name())
//                    .bills(bills)
//                    .totalUnpaid(totalUnpaid)
//                    .totalPaid(totalPaid)
//                    .currency("MAD")
//                    .timestamp(LocalDateTime.now())
//                    .build();
//
//        } catch (Exception e) {
//            log.error("Error standardizing electricity response", e);
//            return createEmptyResponse(clientId);
//        }
//    }
//
//    private String mapStatus(String externalStatus) {
//        return switch (externalStatus.toUpperCase()) {
//            case "UNPAID", "DUE" -> "PENDING";
//            case "PAID", "SETTLED" -> "PAID";
//            case "OVERDUE" -> "OVERDUE";
//            default -> "PENDING";
//        };
//    }
//
//    private Map<String, Object> extractElectricityInfo(JsonNode node) {
//        Map<String, Object> info = new HashMap<>();
//        if (node.has("meterReading")) {
//            info.put("meterReading", node.get("meterReading").asDouble());
//        }
//        if (node.has("kwhConsumed")) {
//            info.put("consumption", node.get("kwhConsumed").asDouble());
//        }
//        if (node.has("contractNumber")) {
//            info.put("contractNumber", node.get("contractNumber").asText());
//        }
//        return info;
//    }
//
//    private StandardizedBillResponse createEmptyResponse(String clientId) {
//        return StandardizedBillResponse.builder()
//                .client(StandardizedBillResponse.ClientInfo.builder().id(clientId).build())
//                .billType(BillType.ELECTRICITY.name())
//                .bills(new ArrayList<>())
//                .totalUnpaid(0.0)
//                .totalPaid(0.0)
//                .currency("MAD")
//                .timestamp(LocalDateTime.now())
//                .build();
//    }
//
//
//
//    @Override
//    public String getBillType() {
//        return BillType.ELECTRICITY.name();
//    }
//
//    @Override
//    public boolean isAvailable() {
//        return enabled;
//    }
//}
