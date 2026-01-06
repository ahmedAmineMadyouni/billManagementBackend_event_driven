//package tn.iteam.billaggregatorservice.adapter.impl;
//
//import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
//import io.github.resilience4j.retry.annotation.Retry;
//import lombok.extern.slf4j.Slf4j;
//import org.springframework.beans.factory.annotation.Value;
//import org.springframework.stereotype.Component;
//import org.springframework.web.client.RestTemplate;
//import tn.iteam.billaggregatorservice.adapter.ExternalBillAdapter;
//import tn.iteam.common.dto.BillDTO;
//import tn.iteam.common.model.BillStatus;
//import tn.iteam.common.model.BillType;
//
//
//import java.time.LocalDate;
//import java.util.ArrayList;
//import java.util.List;
//import java.util.Random;
//
///**
// * DEMO Adapter for Water utility bills
// */
//@Component
//@Slf4j
//public class WaterBillAdapterDemo implements ExternalBillAdapter {
//
//    @Value("${external.api.water.url:http://localhost:9001/api/water/bills}")
//    private String waterApiUrl;
//
//    private final RestTemplate restTemplate;
//    private final Random random = new Random();
//
//    public WaterBillAdapterDemo(RestTemplate restTemplate) {
//        this.restTemplate = restTemplate;
//    }
//
//
//    @Override
//    @CircuitBreaker(name = "waterApi", fallbackMethod = "fetchBillsFallback")
//    @Retry(name = "waterApi")
//    public List<BillDTO> fetchBills(Long clientId) {
//        log.info("Fetching water bills from external API for client: {}", clientId);
//
//        try {
//            // Simulate API call
//            // In production, replace with actual RestTemplate call:
//            // ResponseEntity<WaterBillResponse[]> response = restTemplate.getForEntity(
//            //     waterApiUrl + "?clientId=" + clientId,
//            //     WaterBillResponse[].class
//            // );
//
//            // For demo purposes, generating mock data
//            List<BillDTO> bills = generateMockWaterBills(clientId);
//
//            log.info("Successfully fetched {} water bills", bills.size());
//            return bills;
//
//        } catch (Exception e) {
//            log.error("Error fetching water bills: {}", e.getMessage());
//            throw new RuntimeException("Failed to fetch water bills", e);
//        }
//    }
//
//    @Override
//    public String getProviderName() {
//        return "SONEDE (Water)";
//    }
//
//    @Override
//    public boolean isAvailable() {
//        try {
//            // In production, do a health check
//            // restTemplate.getForEntity(waterApiUrl + "/health", String.class);
//            return true;
//        } catch (Exception e) {
//            log.warn("Water API is not available: {}", e.getMessage());
//            return false;
//        }
//    }
//
//    /**
//     * Fallback method when API is unavailable
//     */
//    public List<BillDTO> fetchBillsFallback(Long clientId, Exception e) {
//        log.warn("Water API fallback activated for client: {}", clientId);
//        return new ArrayList<>();
//    }
//
//    /**
//     * Generate mock water bills for demonstration
//     * Replace this with actual API response parsing
//     */
//    private List<BillDTO> generateMockWaterBills(Long clientId) {
//        List<BillDTO> bills = new ArrayList<>();
//
//        // Generate 1-2 water bills
//        int billCount = random.nextInt(2) + 1;
//
//        for (int i = 0; i < billCount; i++) {
//            BillDTO bill = new BillDTO();
//            bill.setRefBill(System.currentTimeMillis() + i);
//            bill.setDescription("Water consumption - " + LocalDate.now().getMonth());
//            bill.setMontant(50.0 + random.nextDouble() * 150.0);
//            bill.setType(BillType.WATER);
//            bill.setStatus(BillStatus.PENDING);
//            bill.setProvider(getProviderName());
//            bill.setCurrency("MAD");
//            bill.setDueDate(LocalDate.now().plusDays(15));
//            bill.setIssueDate(LocalDate.now().minusDays(5));
//
//            bills.add(bill);
//        }
//
//        return bills;
//    }
//
//
//}
