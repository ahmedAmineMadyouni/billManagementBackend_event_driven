package tn.iteam.billaggregatorservice.service.impl;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.iteam.billaggregatorservice.dao.Bill;
import tn.iteam.billaggregatorservice.exception.BillNotFoundException;
import tn.iteam.billaggregatorservice.mapper.BillMapper;
import tn.iteam.billaggregatorservice.repositories.BillRepository;
import tn.iteam.billaggregatorservice.service.AdapterAggregatorService;
import tn.iteam.billaggregatorservice.service.BillAggregatorService;
import tn.iteam.billaggregatorservice.service.ClientProviderService;
import tn.iteam.billaggregatorservice.service.SyncCoordinatorService;
import tn.iteam.common.dto.BillDTO;
import tn.iteam.common.dto.BillSummaryDTO;
import tn.iteam.common.events.AuditEvent;
import tn.iteam.common.events.BillUpdateEvent;
import tn.iteam.common.model.BillStatus;
import tn.iteam.common.model.BillType;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Service
@Slf4j
@Transactional
public class BillAggregatorServiceImpl implements BillAggregatorService {

    private static final String CACHE_KEY_PREFIX = "bills:client:";
    private static final String AUDIT_TOPIC = "audit-events";
    private static final String BILL_UPDATE_TOPIC = "bill-update-events";
    private static final long CACHE_TTL_HOURS = 24;

    private final BillRepository billRepository;
    private final BillMapper billMapper;
    private final RedisTemplate<String, Object> redisTemplate;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final ObjectMapper objectMapper;
    // Add these fields
    private final SyncCoordinatorService syncCoordinatorService;
    private final ClientProviderService clientProviderService;
    private final AdapterAggregatorService adapterAggregatorService;

    public BillAggregatorServiceImpl(BillRepository billRepository, BillMapper billMapper, RedisTemplate<String, Object> redisTemplate, KafkaTemplate<String, Object> kafkaTemplate, ObjectMapper objectMapper, SyncCoordinatorService syncCoordinatorService, ClientProviderService clientProviderService, AdapterAggregatorService adapterAggregatorService) {
        this.billRepository = billRepository;
        this.billMapper = billMapper;
        this.redisTemplate = redisTemplate;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.syncCoordinatorService = syncCoordinatorService;
        this.clientProviderService = clientProviderService;
        this.adapterAggregatorService = adapterAggregatorService;
    }


    @Override
    @Cacheable(value = "bills", key = "#clientId")
    public List<BillDTO> getBillsByClientId(Long clientId) {
        log.info("Fetching bills for client: {} (checking cache first)", clientId);

        // Try Redis cache first
        String cacheKey = CACHE_KEY_PREFIX + clientId;
        List<BillDTO> cachedBills = getFromCache(cacheKey);

        if (cachedBills != null && !cachedBills.isEmpty()) {
            log.info("Cache HIT for client: {}", clientId);
            publishAuditEvent("BILLS_FETCHED_FROM_CACHE", String.valueOf(clientId),
                    "Bills retrieved from cache for client: " + clientId);
            return cachedBills;
        }

        log.info("Cache MISS for client: {}", clientId);

        // Fetch from database
        List<Bill> bills = billRepository.findALLByClientId(clientId);
        List<BillDTO> billDTOs = bills.stream()
                .map(billMapper::toDTO)
                .collect(Collectors.toList());

        // Store in cache
        if (!billDTOs.isEmpty()) {
            saveToCache(cacheKey, billDTOs);
        }

        publishAuditEvent("BILLS_FETCHED_FROM_DB", String.valueOf(clientId),
                "Bills retrieved from database for client: " + clientId);

        return billDTOs;
    }

    @Override
    public BillSummaryDTO getBillsSummary(Long clientId) {
        log.info("Generating bills summary for client: {}", clientId);

        List<BillDTO> bills = getBillsByClientId(clientId);

        BillSummaryDTO summary = new BillSummaryDTO();
        summary.setClientId(clientId);
        summary.setTotalBills(bills.size());
        summary.setTotalAmount(bills.stream()
                .mapToDouble(BillDTO::getMontant)
                .sum());

        summary.setPendingBills((int) bills.stream()
                .filter(b -> b.getStatus() == BillStatus.PENDING)
                .count());

        summary.setPaidBills((int) bills.stream()
                .filter(b -> b.getStatus() == BillStatus.PAID)
                .count());

        summary.setOverdueBills((int) bills.stream()
                .filter(b -> b.getStatus() == BillStatus.OVERDUE)
                .count());

        summary.setBillsByType(bills.stream()
                .collect(Collectors.groupingBy(
                        BillDTO::getType,
                        Collectors.counting()
                )));

        return summary;
    }

    @Override
    public List<BillDTO> getBillsByClientIdAndType(Long clientId, BillType billType) {
        log.info("Fetching {} bills for client: {}", billType, clientId);

        List<Bill> bills = billRepository.findAllByClientIdAndType(clientId, billType);

        return bills.stream()
                .map(billMapper::toDTO)
                .collect(Collectors.toList());
    }

    @Override
//    @CircuitBreaker(name = "externalApi", fallbackMethod = "fetchBillsFallback")
//    @Retry(name = "externalApi")
    public List<BillDTO> fetchAndAggregateBills(Long clientId) {
        log.info("Requesting bill sync for ALL providers for client: {} via Kafka", clientId);

        try {
            // Get client identifiers from database
            Map<String, String> clientIdentifiers = clientProviderService.getClientIdentifiers(clientId);

            if (clientIdentifiers.isEmpty()) {
                log.warn("No client identifiers found for client: {}", clientId);
                publishAuditEvent("BILL_SYNC_NO_IDENTIFIERS", String.valueOf(clientId),
                        "No account identifiers found for client");
                return getBillsByClientId(clientId);
            }

            // Convert to BillType map for AdapterAggregatorService
            Map<BillType, String> identifiersByType = new HashMap<>();
            for (Map.Entry<String, String> entry : clientIdentifiers.entrySet()) {
                BillType billType = mapProviderToBillType(entry.getKey());
                identifiersByType.put(billType, entry.getValue());
            }
            // Trigger sync for all providers
            adapterAggregatorService.triggerSyncForAllProviders(clientId, identifiersByType);

            publishAuditEvent("BILL_SYNC_ALL_REQUESTED", String.valueOf(clientId),
                    "Bill sync requested for all providers via Kafka for client: " + clientId);

            log.info("Sync for all providers requested for client: {}", clientId);

            // Return current cached data while sync happens in background
            return getBillsByClientId(clientId);

        } catch (Exception e) {
            log.error("Failed to request bill sync for client: {}", clientId, e);
            publishAuditEvent("BILL_SYNC_REQUEST_FAILED", String.valueOf(clientId),
                    "Failed to request sync: " + e.getMessage());
            throw new RuntimeException("Failed to request bill sync", e);
        }
    }


    /**
     * New method: Fetch bills from specific provider
     */
    @Override
    public List<BillDTO> fetchBillsFromProvider(Long clientId, String provider, String accountNumber) {
        log.info("Requesting bill sync for provider: {} for client: {}", provider, clientId);

        try {
            // If account number is provided, save/update the mapping
            if (accountNumber != null && !accountNumber.isEmpty()) {
                String identifierType = determineIdentifierType(provider);
                clientProviderService.saveMapping(clientId, provider, accountNumber, identifierType);
            } else {
                // Get the account number from database if not provided
                accountNumber = clientProviderService.getClientIdentifier(clientId, provider)
                        .orElseThrow(() -> new IllegalArgumentException(
                                "No account identifier found for provider: " + provider));
            }


            // Trigger sync for specific provider
            adapterAggregatorService.triggerSyncForProvider(clientId, provider, accountNumber);

            publishAuditEvent("BILL_SYNC_PROVIDER_REQUESTED", String.valueOf(clientId),
                    "Bill sync requested for provider " + provider + " for client: " + clientId);

            log.info("Sync for provider {} requested for client: {}", provider, clientId);

            // Return current cached data while sync happens in background
            return getBillsByClientId(clientId);

        } catch (Exception e) {
            log.error("Failed to request bill sync for provider: {} for client: {}", provider, clientId, e);
            publishAuditEvent("BILL_SYNC_PROVIDER_FAILED", String.valueOf(clientId),
                    "Failed to request sync for provider " + provider + ": " + e.getMessage());
            throw new RuntimeException("Failed to request bill sync for provider", e);
        }
    }

    @Override
    @CacheEvict(value = "bills", key = "#clientId")
    public void refreshCache(Long clientId) {
        log.info("Refreshing cache for client: {}", clientId);

        String cacheKey = CACHE_KEY_PREFIX + clientId;
        redisTemplate.delete(cacheKey);

        // Fetch fresh data from database
        List<Bill> bills = billRepository.findByClientIdUtilisateur(clientId);
        List<BillDTO> billDTOs = bills.stream()
                .map(billMapper::toDTO)
                .collect(Collectors.toList());

        // Update cache
        if (!billDTOs.isEmpty()) {
            saveToCache(cacheKey, billDTOs);
        }

        publishAuditEvent("CACHE_REFRESHED", String.valueOf(clientId),
                "Cache refreshed for client: " + clientId);

        log.info("Cache refreshed successfully for client: {}", clientId);
    }

    @Override
    public BillDTO getBillById(Long billId) {
        log.info("Fetching bill: {}", billId);

        Bill bill = billRepository.findById(billId)
                .orElseThrow(() -> new BillNotFoundException("Bill not found with ID: " + billId));

        return billMapper.toDTO(bill);
    }

    @Override
    public BillDTO updateBillStatus(Long billId, String status) {
        log.info("Updating bill {} status to: {}", billId, status);

        Bill bill = billRepository.findById(billId)
                .orElseThrow(() -> new BillNotFoundException("Bill not found with ID: " + billId));

        BillStatus oldStatus = bill.getStatus();
        bill.setStatus(BillStatus.valueOf(status.toUpperCase()));

        Bill updatedBill = billRepository.save(bill);

        // Invalidate cache
        refreshCache(bill.getClientId());

        // Publish events
        publishBillStatusChangeEvent(billId, oldStatus, bill.getStatus());
        publishAuditEvent("BILL_STATUS_UPDATED", String.valueOf(billId),
                "Bill status changed from " + oldStatus + " to " + status);

        return billMapper.toDTO(updatedBill);
    }

    @Override
    public void deleteBill(Long billId) {
        log.info("Deleting bill: {}", billId);

        Bill bill = billRepository.findById(billId)
                .orElseThrow(() -> new BillNotFoundException("Bill not found with ID: " + billId));

        Long clientId = bill.getClientId();

        billRepository.delete(bill);

        // Invalidate cache
        refreshCache(clientId);

        publishAuditEvent("BILL_DELETED", String.valueOf(billId),
                "Bill deleted: " + billId);

        log.info("Bill deleted successfully: {}", billId);
    }

    /**
     * Get bills from Redis cache
     */
    private List<BillDTO> getFromCache(String key) {
        try {
            Object cached = redisTemplate.opsForValue().get(key);
            if (cached != null) {
                return objectMapper.convertValue(cached, new TypeReference<List<BillDTO>>() {});
            }
        } catch (Exception e) {
            log.error("Error retrieving from cache: {}", e.getMessage());
        }
        return null;
    }

    /**
     * Save bills to Redis cache with TTL
     */
    private void saveToCache(String key, List<BillDTO> bills) {
        try {
            redisTemplate.opsForValue().set(key, bills, CACHE_TTL_HOURS, TimeUnit.HOURS);
            log.debug("Saved {} bills to cache with key: {}", bills.size(), key);
        } catch (Exception e) {
            log.error("Error saving to cache: {}", e.getMessage());
        }
    }


    private String determineIdentifierType(String provider) {
        // Could come from ProviderRegistryService in real implementation
        return switch (provider.toUpperCase()) {
            case "WATER" -> "CIN";
            case "ELECTRICITY" -> "CONTRACT";
            case "NETFLIX" -> "EMAIL";
            case "CITY" -> "TAX_ID";
            case "GAS" -> "CONTRACT";
            case "INTERNET" -> "ACCOUNT_NUMBER";
            case "PHONE" -> "PHONE_NUMBER";
            default -> "UNKNOWN";
        };
    }
    private BillType mapProviderToBillType(String provider) {
        switch (provider.toUpperCase()) {
            case "WATER": return BillType.WATER;
            case "ELECTRICITY": return BillType.ELECTRICITY;
            case "NETFLIX": return BillType.NETFLIX;
            case "CITY": return BillType.CITY;
            case "GAS": return BillType.GAZ;
            case "INTERNET": return BillType.INTERNET;
            case "PHONE": return BillType.PHONE;
            default: return BillType.OTHER;
        }
    }

    /**
     * Publish bill status change event
     */
    private void publishBillStatusChangeEvent(Long billId, BillStatus oldStatus, BillStatus newStatus) {
        try {
            BillUpdateEvent event = BillUpdateEvent.builder()
                    .billId(billId)
                    .oldStatus(oldStatus.name())
                    .newStatus(newStatus.name())
                    .timestamp(LocalDateTime.now())
                    .eventType("BILL_STATUS_CHANGED")
                    .build();

            kafkaTemplate.send(BILL_UPDATE_TOPIC, String.valueOf(billId), event);
            log.debug("Published bill status change event for bill: {}", billId);
        } catch (Exception e) {
            log.error("Failed to publish bill status change event: {}", e.getMessage());
        }
    }

    /**
     * Publish audit event to Kafka
     */
    private void publishAuditEvent(String action, String username, String details) {
        try {
            AuditEvent auditEvent = AuditEvent.builder()
                    .action(action)
                    .username(username)
                    .timestamp(LocalDateTime.now())
                    .details(details)
                    .serviceName("bill-aggregator-service")
                    .build();

            kafkaTemplate.send(AUDIT_TOPIC, username, auditEvent);
            log.debug("Audit event published: {} for user: {}", action, username);
        } catch (Exception e) {
            log.error("Failed to publish audit event: {}", e.getMessage());
        }
    }

}
