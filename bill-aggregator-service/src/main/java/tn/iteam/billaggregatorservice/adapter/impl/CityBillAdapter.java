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
//import java.util.*;
//import java.util.concurrent.CompletableFuture;
//
//@Slf4j
//@Component
//public class CityBillAdapter implements BillAdapter {
//    private final RestTemplate restTemplate;
//    private final ObjectMapper objectMapper;
//
//    @Value("${external.api.city.url}")
//    private String cityApiUrl;
//
//    @Value("${external.api.city.enabled}")
//    private boolean enabled;
//
//    public CityBillAdapter(RestTemplate restTemplate, ObjectMapper objectMapper) {
//        this.restTemplate = restTemplate;
//        this.objectMapper = objectMapper;
//    }
//
//    @Override
//    @Async
//    public CompletableFuture<StandardizedBillResponse> fetchBills(String clientId) {
//        log.info("Fetching city bills for client: {}", clientId);
//
//        try {
//            String url = cityApiUrl + "/municipal/charges?resident=" + clientId;
//            String response = restTemplate.getForObject(url, String.class);
//            StandardizedBillResponse standardized = standardizeResponse(response, clientId);
//
//            return CompletableFuture.completedFuture(standardized);
//
//        } catch (Exception e) {
//            log.error("Error fetching city bills", e);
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
//            JsonNode charges = root.get("charges");
//            if (charges != null && charges.isArray()) {
//                for (JsonNode charge : charges) {
//                    double amount = charge.get("chargeAmount").asDouble();
//                    String status = charge.get("paymentStatus").asText();
//
//                    StandardizedBillResponse.BillInfo bill = StandardizedBillResponse.BillInfo.builder()
//                            .billId(charge.get("chargeId").asText())
//                            .description(charge.get("chargeType").asText() + " - Municipal Tax")
//                            .amount(amount)
//                            .dueDate(charge.get("dueDate").asText())
//                            .status(mapStatus(status))
//                            .paymentDate(charge.has("paidDate") ?
//                                    charge.get("paidDate").asText() : null)
//                            .additionalInfo(extractCityInfo(charge))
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
//                            .name(root.path("residentName").asText())
//                            .email(root.path("contactEmail").asText())
//                            .build())
//                    .billType(BillType.CITY.name())
//                    .bills(bills)
//                    .totalUnpaid(totalUnpaid)
//                    .totalPaid(totalPaid)
//                    .currency("MAD")
//                    .timestamp(LocalDateTime.now())
//                    .build();
//
//        } catch (Exception e) {
//            log.error("Error standardizing city bill response", e);
//            return createEmptyResponse(clientId);
//        }
//    }
//
//    private String mapStatus(String externalStatus) {
//        return switch (externalStatus.toUpperCase()) {
//            case "OUTSTANDING", "PENDING" -> "PENDING";
//            case "PAID", "CLEARED" -> "PAID";
//            case "OVERDUE", "LATE" -> "OVERDUE";
//            default -> "PENDING";
//        };
//    }
//
//    private Map<String, Object> extractCityInfo(JsonNode node) {
//        Map<String, Object> info = new HashMap<>();
//        if (node.has("propertyAddress")) {
//            info.put("propertyAddress", node.get("propertyAddress").asText());
//        }
//        if (node.has("taxYear")) {
//            info.put("taxYear", node.get("taxYear").asInt());
//        }
//        if (node.has("chargeType")) {
//            info.put("chargeType", node.get("chargeType").asText());
//        }
//        return info;
//    }
//
//    private StandardizedBillResponse createEmptyResponse(String clientId) {
//        return StandardizedBillResponse.builder()
//                .client(StandardizedBillResponse.ClientInfo.builder().id(clientId).build())
//                .billType(BillType.CITY.name())
//                .bills(new ArrayList<>())
//                .totalUnpaid(0.0)
//                .totalPaid(0.0)
//                .currency("MAD")
//                .timestamp(LocalDateTime.now())
//                .build();
//    }
//
//    @Override
//    public String getBillType() {
//        return BillType.CITY.name();
//    }
//
//    @Override
//    public boolean isAvailable() {
//        return enabled;
//    }
//}
