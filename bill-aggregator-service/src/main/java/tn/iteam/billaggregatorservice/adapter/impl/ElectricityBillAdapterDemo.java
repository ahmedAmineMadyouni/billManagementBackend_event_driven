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
//import java.time.LocalDate;
//import java.util.ArrayList;
//import java.util.List;
//import java.util.Random;
//
///**
// * Adapter for Electricity utility bills
// */
//@Component
//@Slf4j
//public class ElectricityBillAdapterDemo implements ExternalBillAdapter {
//
//    @Value("${external.api.electricity.url:http://localhost:9002/api/electricity/bills}")
//    private String electricityApiUrl;
//
//    private final RestTemplate restTemplate;
//    private final Random random = new Random();
//
//    public ElectricityBillAdapterDemo(RestTemplate restTemplate) {
//        this.restTemplate = restTemplate;
//    }
//
//
//    @Override
//    @CircuitBreaker(name = "electricityApi", fallbackMethod = "fetchBillsFallback")
//    @Retry(name = "electricityApi")
//    public List<BillDTO> fetchBills(Long clientId) {
//        log.info("Fetching electricity bills from external API for client: {}", clientId);
//
//        try {
//            // Simulate API call
//            // In production:
//            // ResponseEntity<ElectricityBillResponse[]> response = restTemplate.getForEntity(
//            //     electricityApiUrl + "?clientId=" + clientId,
//            //     ElectricityBillResponse[].class
//            // );
//
//            List<BillDTO> bills = generateMockElectricityBills(clientId);
//
//            log.info("Successfully fetched {} electricity bills", bills.size());
//            return bills;
//
//        } catch (Exception e) {
//            log.error("Error fetching electricity bills: {}", e.getMessage());
//            throw new RuntimeException("Failed to fetch electricity bills", e);
//        }
//    }
//
//    @Override
//    public String getProviderName() {
//        return "STEG (Electricity)";
//    }
//
//    @Override
//    public boolean isAvailable() {
//        try {
//            return true;
//        } catch (Exception e) {
//            log.warn("Electricity API is not available: {}", e.getMessage());
//            return false;
//        }
//    }
//
//    public List<BillDTO> fetchBillsFallback(Long clientId, Exception e) {
//        log.warn("Electricity API fallback activated for client: {}", clientId);
//        return new ArrayList<>();
//    }
//
//    private List<BillDTO> generateMockElectricityBills(Long clientId) {
//        List<BillDTO> bills = new ArrayList<>();
//
//        int billCount = random.nextInt(2) + 1;
//
//        for (int i = 0; i < billCount; i++) {
//            BillDTO bill = new BillDTO();
//            bill.setRefBill(System.currentTimeMillis() + i + 1000);
//            bill.setDescription("Electricity consumption - " + LocalDate.now().getMonth());
//            bill.setMontant(100.0 + random.nextDouble() * 300.0);
//            bill.setType(BillType.ELECTRICITY);
//            bill.setStatus(BillStatus.PENDING);
//            bill.setProvider(getProviderName());
//            bill.setCurrency("MAD");
//            bill.setDueDate(LocalDate.now().plusDays(20));
//            bill.setIssueDate(LocalDate.now().minusDays(3));
//
//            bills.add(bill);
//        }
//
//        return bills;
//    }
//}
