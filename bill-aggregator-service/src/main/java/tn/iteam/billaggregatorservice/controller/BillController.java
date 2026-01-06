package tn.iteam.billaggregatorservice.controller;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import tn.iteam.billaggregatorservice.service.AdapterAggregatorService;
import tn.iteam.billaggregatorservice.service.BillAggregatorService;
import tn.iteam.billaggregatorservice.service.SyncCoordinatorService;
import tn.iteam.common.dto.BillDTO;
import tn.iteam.common.dto.BillSummaryDTO;
import tn.iteam.common.model.BillType;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/bills")
@Slf4j
public class BillController {
    private final BillAggregatorService billAggregatorService;
    private final AdapterAggregatorService adapterAggregatorService;
    private final SyncCoordinatorService syncCoordinatorService;

    public BillController(BillAggregatorService billAggregatorService, AdapterAggregatorService adapterAggregatorService, SyncCoordinatorService syncCoordinatorService){
        this.billAggregatorService = billAggregatorService;
        this.adapterAggregatorService = adapterAggregatorService;
        this.syncCoordinatorService = syncCoordinatorService;
    }

    /**
     * Get all bills for a client (with Redis caching)
     */
    @GetMapping("/client/{clientId}")
    @PreAuthorize("hasRole('ADMIN') or @billSecurity.isClientOwner(authentication, #clientId)")
    public ResponseEntity<Map<String, Object>> getBillsByClientId(@PathVariable Long clientId) {
        log.info("REST request to get bills for client: {}", clientId);

        List<BillDTO> bills = billAggregatorService.getBillsByClientId(clientId);

        Map<String, Object> response = new HashMap<>();
        response.put("clientId", clientId);
        response.put("totalBills", bills.size());
        response.put("bills", bills);

        return ResponseEntity.ok(response);
    }

    /**
     * Get bills summary for a client
     */
    @GetMapping("/client/{clientId}/summary")
    @PreAuthorize("hasRole('ADMIN') or @billSecurity.isClientOwner(authentication, #clientId)")
    public ResponseEntity<BillSummaryDTO> getBillsSummary(@PathVariable Long clientId) {
        log.info("REST request to get bills summary for client: {}", clientId);

        BillSummaryDTO summary = billAggregatorService.getBillsSummary(clientId);

        return ResponseEntity.ok(summary);
    }

    /**
     * Get bills by type for a client
     */
    @GetMapping("/client/{clientId}/type/{billType}")
    @PreAuthorize("hasRole('ADMIN') or @billSecurity.isClientOwner(authentication, #clientId)")
    public ResponseEntity<List<BillDTO>> getBillsByType(
            @PathVariable Long clientId,
            @PathVariable BillType billType) {

        log.info("REST request to get {} bills for client: {}", billType, clientId);

        List<BillDTO> bills = billAggregatorService.getBillsByClientIdAndType(clientId, billType);

        return ResponseEntity.ok(bills);
    }


    /**
     * Fetch bills from ALL providers for a client
     */
    @PostMapping("/clients/{clientId}/fetch-all")
    @PreAuthorize("hasRole('ADMIN') or @billSecurity.isClientOwner(authentication, #clientId)")
    public ResponseEntity<Map<String, Object>> fetchBillsFromExternalAPIs(@PathVariable Long clientId) {
        log.info("REST request to fetch bills from ALL providers for client: {} (via Kafka)", clientId);

        // Trigger sync via Kafka
        List<BillDTO> cachedBills = billAggregatorService.fetchAndAggregateBills(clientId);

        Map<String, Object> response = new HashMap<>();
        response.put("message", "Bill sync requested for all providers successfully");
        response.put("clientId", clientId);
        response.put("totalBillsCached", cachedBills.size());
        response.put("cachedBills", cachedBills);
        response.put("note", "Bills will be updated shortly. Please refresh in a moment.");

        return ResponseEntity.accepted().body(response); // 202 Accepted
    }

    /**
     * Fetch bills from SPECIFIC provider for a client
     */
    @PostMapping("/client/{clientId}/fetch/{provider}")
    @PreAuthorize("hasRole('ADMIN') or @billSecurity.isClientOwner(authentication, #clientId)")
    public ResponseEntity<Map<String, Object>> fetchBillsFromProvider(
            @PathVariable Long clientId,
            @PathVariable String provider,
            @RequestParam(required = false) String accountNumber) {
        log.info("REST request to fetch bills from provider {} for client: {}", provider, clientId);

        // If account number not provided, try to get it from somewhere
        if (accountNumber == null) {
            accountNumber = getDefaultAccountNumber(provider);
        }

        List<BillDTO> cachedBills = billAggregatorService.fetchBillsFromProvider(
                clientId, provider, accountNumber);

        Map<String, Object> response = new HashMap<>();
        response.put("message", "Bill sync requested for provider: " + provider);
        response.put("clientId", clientId);
        response.put("provider", provider);
        response.put("accountNumber", accountNumber);
        response.put("totalBillsCached", cachedBills.size());
        response.put("note", "Bills will be updated shortly. Please refresh in a moment.");

        return ResponseEntity.accepted().body(response);
    }

    /**
     * Get sync status for all providers
     */
    @GetMapping("/clients/{clientId}/sync-status")
    @PreAuthorize("hasRole('ADMIN') or @billSecurity.isClientOwner(authentication, #clientId)")
    public ResponseEntity<Map<String, Object>> getSyncStatus(@PathVariable Long clientId) {
        log.info("REST request to get sync status for client: {}", clientId);
        // Could check Redis for sync status
        // Or query sync_logs via a service call
        Map<String, Map<String, Object>> allStatus =
                syncCoordinatorService.getAllProviderSyncStatus(clientId);

        Map<String, Object> response = new HashMap<>();
        response.put("clientId", clientId);
        response.put("syncStatus", allStatus);
        response.put("timestamp", LocalDateTime.now().toString());

        return ResponseEntity.ok(response);
    }

    /**
     * Get available providers (for admin dashboard)
     */
    @GetMapping("/providers/available")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> getAvailableProviders() {
        log.info("REST request to get available providers");

        List<String> providers = adapterAggregatorService.getAvailableProviders();

        Map<String, Object> response = new HashMap<>();
        response.put("availableProviders", providers);
        response.put("total", providers.size());
        response.put("timestamp", LocalDateTime.now().toString());

        return ResponseEntity.ok(response);
    }

    /**
     * Get provider sync history
     */
    @GetMapping("/client/{clientId}/sync-history")
    @PreAuthorize("hasRole('ADMIN') or @billSecurity.isClientOwner(authentication, #clientId)")
    public ResponseEntity<Map<String, Object>> getSyncHistory(
            @PathVariable Long clientId,
            @RequestParam(required = false) String provider) {

        log.info("REST request to get sync history for client: {}, provider: {}",
                clientId, provider != null ? provider : "ALL");

        // This would query sync_logs from bill-sync-worker DB
        // For now, return mock data

        Map<String, Object> response = new HashMap<>();
        response.put("clientId", clientId);
        response.put("history", Arrays.asList(
                Map.of("provider", "WATER", "timestamp", LocalDateTime.now().minusHours(2).toString(),
                        "status", "COMPLETED", "bills", 3),
                Map.of("provider", "ELECTRICITY", "timestamp", LocalDateTime.now().minusDays(1).toString(),
                        "status", "COMPLETED", "bills", 2),
                Map.of("provider", "NETFLIX", "timestamp", LocalDateTime.now().minusDays(3).toString(),
                        "status", "FAILED", "bills", 0, "error", "API timeout")
        ));

        return ResponseEntity.ok(response);
    }

    /**
     * Refresh bills cache for a client
     */
    @PostMapping("/client/{clientId}/refresh-cache")
    @PreAuthorize("hasRole('ADMIN') or @billSecurity.isClientOwner(authentication, #clientId)")
    public ResponseEntity<Map<String, String>> refreshCache(@PathVariable Long clientId) {
        log.info("REST request to refresh cache for client: {}", clientId);

        billAggregatorService.refreshCache(clientId);

        Map<String, String> response = new HashMap<>();
        response.put("message", "Cache refreshed successfully");
        response.put("clientId", String.valueOf(clientId));

        return ResponseEntity.ok(response);
    }

    /**
     * Get bill by ID
     */
    @GetMapping("/{billId}")
    @PreAuthorize("hasRole('ADMIN') or @billSecurity.isBillOwner(authentication, #billId)")
    public ResponseEntity<BillDTO> getBillById(@PathVariable Long billId) {
        log.info("REST request to get bill: {}", billId);

        BillDTO bill = billAggregatorService.getBillById(billId);

        return ResponseEntity.ok(bill);
    }

    /**
     * Update bill status
     */
    @PatchMapping("/{billId}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<BillDTO> updateBillStatus(
            @PathVariable Long billId,
            @RequestParam String status) {

        log.info("REST request to update bill {} status to: {}", billId, status);

        BillDTO updatedBill = billAggregatorService.updateBillStatus(billId, status);

        return ResponseEntity.ok(updatedBill);
    }

    /**
     * Delete bill
     */
    @DeleteMapping("/{billId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, String>> deleteBill(@PathVariable Long billId) {
        log.info("REST request to delete bill: {}", billId);

        billAggregatorService.deleteBill(billId);

        Map<String, String> response = new HashMap<>();
        response.put("message", "Bill deleted successfully");
        response.put("billId", String.valueOf(billId));

        return ResponseEntity.ok(response);
    }

    /**
     * Health check
     */
    @GetMapping("/health")
    public ResponseEntity<Map<String, String>> health() {
        Map<String, String> health = new HashMap<>();
        health.put("status", "UP");
        health.put("service", "bill-aggregator-service");
        return ResponseEntity.ok(health);
    }

    @GetMapping("/health-details")
    public ResponseEntity<Map<String, Object>> healthDetails() {
        Map<String, Object> health = new HashMap<>();
        health.put("service", "bill-aggregator-service");
        health.put("status", "UP");
        health.put("mode", "KAFKA_SYNC");
        health.put("cache", "Redis");
        health.put("database", "MySQL");
        health.put("syncWorker", "Connected via Kafka");

        return ResponseEntity.ok(health);
    }

    private String getDefaultAccountNumber(String provider) {
        // In real system, fetch from configuration or database
        Map<String, String> defaults = Map.of(
                "WATER", "12345678",
                "ELECTRICITY", "987654321",
                "NETFLIX", "user@example.com"
        );

        return defaults.get(provider.toUpperCase());
    }


}
