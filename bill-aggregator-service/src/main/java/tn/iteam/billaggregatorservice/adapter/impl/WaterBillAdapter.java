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
///**
// * Adapter for Water utility bills
// */
//@Slf4j
//@Component
//public class WaterBillAdapter implements BillAdapter {
//
//    private final RestTemplate restTemplate;
//    private final ObjectMapper objectMapper;
//
//    @Value("${external.api.water.url:http://water-api.example.com}")
//    private String waterApiUrl;
//
//    @Value("${external.api.water.enabled:true}")
//    private boolean enabled;
//
//    public WaterBillAdapter(RestTemplate restTemplate, ObjectMapper objectMapper) {
//        this.restTemplate = restTemplate;
//        this.objectMapper = objectMapper;
//    }
//
//
//
//    @Override
//    @Async
//    public CompletableFuture<StandardizedBillResponse> fetchBills(String clientId) {
//        log.info("Fetching water bills for client: {}", clientId);
//
//        try {
//            // Call external water API
//            String url = waterApiUrl + "/api/bills?clientId=" + clientId;
//            String response = restTemplate.getForObject(url, String.class);
//            // Parse and standardize response
//            StandardizedBillResponse standardized = standardizeResponse(response, clientId);
//
//            log.info("Successfully fetched {} water bills for client: {}",
//                    standardized.getBills().size(), clientId);
//
//            return CompletableFuture.completedFuture(standardized);
//        } catch (Exception e) {
//            log.error("Error fetching water bills for client: {}", clientId, e);
//            return CompletableFuture.completedFuture(createEmptyResponse(clientId));
//        }
//    }
//
//    private StandardizedBillResponse standardizeResponse(String rawResponse, String clientId) {
//        try {
//            JsonNode root = objectMapper.readTree(rawResponse);
//
//            List<StandardizedBillResponse.BillInfo> bills = new ArrayList<>();
//            double totalUnpaid = 0.0;
//            double totalPaid = 0.0;
//
//            JsonNode billsArray = root.get("bills");
//            if (billsArray != null && billsArray.isArray()) {
//                for (JsonNode billNode : billsArray) {
//                    StandardizedBillResponse.BillInfo bill = StandardizedBillResponse.BillInfo.builder()
//                            .billId(billNode.get("id").asText())
//                            .description(billNode.get("description").asText("Water Bill"))
//                            .amount(billNode.get("amount").asDouble())
//                            .dueDate(billNode.get("dueDate").asText())
//                            .status(billNode.get("status").asText())
//                            .paymentDate(billNode.has("paymentDate") ?
//                                    billNode.get("paymentDate").asText() : null)
//                            .additionalInfo(extractAdditionalInfo(billNode))
//                            .build();
//
//                    bills.add(bill);
//
//                    if ("PENDING".equals(bill.getStatus())) {
//                        totalUnpaid += bill.getAmount();
//                    } else if ("PAID".equals(bill.getStatus())) {
//                        totalPaid += bill.getAmount();
//                    }
//                }
//            }
//
//            return StandardizedBillResponse.builder()
//                    .client(StandardizedBillResponse.ClientInfo.builder()
//                            .id(clientId)
//                            .name(root.path("clientName").asText())
//                            .email(root.path("clientEmail").asText())
//                            .build())
//                    .billType(BillType.WATER.name())
//                    .bills(bills)
//                    .totalUnpaid(totalUnpaid)
//                    .totalPaid(totalPaid)
//                    .currency("MAD")
//                    .timestamp(LocalDateTime.now())
//                    .build();
//
//        } catch (Exception e) {
//            log.error("Error standardizing water bill response", e);
//            return createEmptyResponse(clientId);
//        }
//    }
//
//    private Map<String, Object> extractAdditionalInfo(JsonNode node) {
//        Map<String, Object> info = new HashMap<>();
//        if (node.has("meterNumber")) {
//            info.put("meterNumber", node.get("meterNumber").asText());
//        }
//        if (node.has("consumption")) {
//            info.put("consumption", node.get("consumption").asDouble());
//        }
//        if (node.has("period")) {
//            info.put("period", node.get("period").asText());
//        }
//        return info;
//    }
//
//    private StandardizedBillResponse createEmptyResponse(String clientId) {
//        return StandardizedBillResponse.builder()
//                .client(StandardizedBillResponse.ClientInfo.builder()
//                        .id(clientId)
//                        .build())
//                .billType(BillType.WATER.name())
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
//        return BillType.WATER.name();
//    }
//
//    @Override
//    public boolean isAvailable() {
//        return enabled;
//    }
//}
