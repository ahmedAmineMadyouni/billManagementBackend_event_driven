package tn.iteam.billaggregatorservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import tn.iteam.common.events.BillUpdateEvent;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

@Service
@Slf4j
public class SyncCoordinatorService {

    private static final String SYNC_STATUS_KEY_PREFIX = "sync:client:";
    private static final String PROVIDER_STATUS_KEY_PREFIX = "provider:status:";
    private static final Duration SYNC_TIMEOUT = Duration.ofMinutes(5);

    private final RedisTemplate<String, Object> redisTemplate;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final ObjectMapper objectMapper;

    // Add provider configuration
    private final Map<String, String> providerConfigs = Map.of(
            "WATER", "SONEDE",
            "ELECTRICITY", "STEG",
            "NETFLIX", "Netflix",
            "CITY", "Municipality",
            "GAS", "Gaz Provider",
            "INTERNET", "ISP",
            "PHONE", "Telecom"
    );

    public SyncCoordinatorService(RedisTemplate<String, Object> redisTemplate, KafkaTemplate<String, Object> kafkaTemplate, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }


    public void startSync(Long clientId, String provider, String accountNumber) {
        String syncKey = SYNC_STATUS_KEY_PREFIX + clientId + ":" + provider;

        Map<String, Object> syncStatus = new HashMap<>();
        syncStatus.put("clientId", clientId);
        syncStatus.put("provider", provider);
        syncStatus.put("providerName", providerConfigs.getOrDefault(provider, provider));
        syncStatus.put("status", "STARTED");
        syncStatus.put("startedAt", LocalDateTime.now().toString());
        syncStatus.put("accountNumber", accountNumber);
        syncStatus.put("billsSynced", 0);

        redisTemplate.opsForValue().set(syncKey, syncStatus, SYNC_TIMEOUT);

        // Publish sync request with provider information
        // Send SYNC_REQUEST event with complete information
        BillUpdateEvent event = BillUpdateEvent.builder()
                .clientId(clientId)
                .provider(provider)
                .accountNumber(accountNumber)
                .identifierType(determineIdentifierType(provider))
                .timestamp(LocalDateTime.now())
                .eventType("SYNC_REQUEST")
                .requestedBy("System") // Could get from security context
                .reason("Manual sync")
                .build();

        kafkaTemplate.send("bill-update-events", String.valueOf(clientId), event);

        log.info("Sync started for client: {}, provider: {}", clientId, provider);
    }

    public void markSyncCompleted(Long clientId, String provider, int billsCount) {
        String syncKey = SYNC_STATUS_KEY_PREFIX + clientId + ":" + provider;

        Object existing = redisTemplate.opsForValue().get(syncKey);
        Map<String, Object> syncStatus;
        if (existing instanceof Map) {
            syncStatus = (Map<String, Object>) existing;
        } else {
            syncStatus = new HashMap<>();
        }
        syncStatus.put("status", "COMPLETED");
        syncStatus.put("completedAt", LocalDateTime.now().toString());
        syncStatus.put("billsCount", billsCount);
        syncStatus.put("billsSynced", billsCount);
        syncStatus.put("clientId", clientId);
        syncStatus.put("provider", provider);

        redisTemplate.opsForValue().set(syncKey, syncStatus, Duration.ofHours(1));

        log.info("Sync completed for client: {}, provider: {}, bills: {}",
                clientId, provider, billsCount);
    }

    public Map<String, Object> getSyncStatus(Long clientId, String provider) {
        String syncKey = SYNC_STATUS_KEY_PREFIX + clientId + ":" + provider;
        Object status = redisTemplate.opsForValue().get(syncKey);

        if (status instanceof Map) {
            return (Map<String, Object>) status;
        }

        return Map.of(
                "clientId", clientId,
                "provider", provider,
                "providerName", providerConfigs.getOrDefault(provider, provider),
                "status", "NOT_STARTED",
                "lastUpdated", LocalDateTime.now().minusDays(1).toString()
        );
    }

    /**
     * Get sync status for all providers of a client
     */
    public Map<String, Map<String, Object>> getAllProviderSyncStatus(Long clientId) {
        Map<String, Map<String, Object>> allStatus = new HashMap<>();

        for (String provider : providerConfigs.keySet()) {
            allStatus.put(provider, getSyncStatus(clientId, provider));
        }

        return allStatus;
    }

    /**
     * Update provider availability status
     */
    public void updateProviderStatus(String provider, boolean available, String message) {
        String statusKey = PROVIDER_STATUS_KEY_PREFIX + provider;

        Map<String, Object> status = Map.of(
                "provider", provider,
                "available", available,
                "message", message,
                "lastChecked", LocalDateTime.now().toString()
        );

        redisTemplate.opsForValue().set(statusKey, status, Duration.ofHours(24));
    }


    /**
     * NEW METHOD: Start sync for all providers
     */
    public void startSyncForAllProviders(Long clientId, Map<String, String> providerMappings) {
        log.info("Starting sync for ALL providers for client: {}", clientId);

        if (providerMappings == null || providerMappings.isEmpty()) {
            log.warn("No provider mappings for client: {}", clientId);
            return;
        }

        // Send SYNC_ALL event with all provider mappings
        BillUpdateEvent event = BillUpdateEvent.builder()
                .clientId(clientId)
                .providerMappings(providerMappings)
                .timestamp(LocalDateTime.now())
                .eventType("SYNC_ALL")
                .requestedBy("System")
                .reason("Sync all providers")
                .build();

        kafkaTemplate.send("bill-update-events", String.valueOf(clientId), event);

        log.info("SYNC_ALL event sent for client {} with {} providers",
                clientId, providerMappings.size());

        // Update sync status for each provider
        for (Map.Entry<String, String> entry : providerMappings.entrySet()) {
            String provider = entry.getKey();
            String syncKey = SYNC_STATUS_KEY_PREFIX + clientId + ":" + provider;

            Map<String, Object> syncStatus = new HashMap<>();
            syncStatus.put("clientId", clientId);
            syncStatus.put("provider", provider);
            syncStatus.put("status", "STARTED");
            syncStatus.put("startedAt", LocalDateTime.now().toString());
            syncStatus.put("accountNumber", entry.getValue());

            redisTemplate.opsForValue().set(syncKey, syncStatus, SYNC_TIMEOUT);
        }
    }

    private String determineIdentifierType(String provider) {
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
}
