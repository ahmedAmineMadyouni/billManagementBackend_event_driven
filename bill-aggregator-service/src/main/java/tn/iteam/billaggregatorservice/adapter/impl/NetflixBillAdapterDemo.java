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
// * Adapter for Netflix subscription bills
// */
//@Component
//@Slf4j
//public class NetflixBillAdapterDemo implements ExternalBillAdapter {
//    @Value("${external.api.netflix.url:http://localhost:9003/api/netflix/subscription}")
//    private String netflixApiUrl;
//
//    private final RestTemplate restTemplate;
//    private final Random random = new Random();
//
//    public NetflixBillAdapterDemo(RestTemplate restTemplate) {
//        this.restTemplate = restTemplate;
//    }
//
//    @Override
//    @CircuitBreaker(name = "netflixApi", fallbackMethod = "fetchBillsFallback")
//    @Retry(name = "netflixApi")
//    public List<BillDTO> fetchBills(Long clientId) {
//        log.info("Fetching Netflix subscription bills for client: {}", clientId);
//
//        try {
//            List<BillDTO> bills = generateMockNetflixBills(clientId);
//
//            log.info("Successfully fetched {} Netflix bills", bills.size());
//            return bills;
//
//        } catch (Exception e) {
//            log.error("Error fetching Netflix bills: {}", e.getMessage());
//            throw new RuntimeException("Failed to fetch Netflix bills", e);
//        }
//    }
//
//    @Override
//    public String getProviderName() {
//        return "Netflix";
//    }
//
//    @Override
//    public boolean isAvailable() {
//        try {
//            return true;
//        } catch (Exception e) {
//            log.warn("Netflix API is not available: {}", e.getMessage());
//            return false;
//        }
//    }
//
//    public List<BillDTO> fetchBillsFallback(Long clientId, Exception e) {
//        log.warn("Netflix API fallback activated for client: {}", clientId);
//        return new ArrayList<>();
//    }
//
//    private List<BillDTO> generateMockNetflixBills(Long clientId) {
//        List<BillDTO> bills = new ArrayList<>();
//
//        // Usually only 1 subscription
//        BillDTO bill = new BillDTO();
//        bill.setRefBill(System.currentTimeMillis() + 2000);
//        bill.setDescription("Netflix Premium Subscription - Monthly");
//        bill.setMontant(99.99);
//        bill.setType(BillType.NETFLIX);
//        bill.setStatus(BillStatus.PENDING);
//        bill.setProvider(getProviderName());
//        bill.setCurrency("MAD");
//        bill.setDueDate(LocalDate.now().plusDays(5));
//        bill.setIssueDate(LocalDate.now().minusDays(25));
//
//        bills.add(bill);
//
//        return bills;
//    }
//}
