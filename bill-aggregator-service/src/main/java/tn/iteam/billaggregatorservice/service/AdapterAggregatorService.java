package tn.iteam.billaggregatorservice.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import tn.iteam.billaggregatorservice.dao.Bill;
import tn.iteam.billaggregatorservice.mapper.BillMapper;
import tn.iteam.billaggregatorservice.repositories.BillRepository;
import tn.iteam.common.dto.BillDTO;
import tn.iteam.common.dto.UnifiedBillDTO;
import tn.iteam.common.events.AuditEvent;
import tn.iteam.common.events.BillUpdateEvent;
import tn.iteam.common.model.BillType;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Service that orchestrates calls to all bill adapters
 * Aggregates bills from multiple providers
 */
@Service
@Slf4j
public class AdapterAggregatorService {

    private static final String AUDIT_TOPIC = "audit-events";
    private static final String BILL_UPDATE_TOPIC = "bill-update-events";

    private final ProviderRegistryService providerRegistryService;
    private final SyncCoordinatorService syncCoordinatorService;
    private final KafkaTemplate<String, Object> kafkaTemplate;

    public AdapterAggregatorService(ProviderRegistryService providerRegistryService,
                                    SyncCoordinatorService syncCoordinatorService,
                                    KafkaTemplate<String, Object> kafkaTemplate) {
        this.providerRegistryService = providerRegistryService;
        this.syncCoordinatorService = syncCoordinatorService;
        this.kafkaTemplate = kafkaTemplate;
    }


    public void triggerSyncForAllProviders(Long clientId, Map<BillType, String> clientIdentifiers) {
        log.info("Triggering sync for all providers for client: {}", clientId);

        if (clientIdentifiers == null || clientIdentifiers.isEmpty()) {
            log.warn("No client identifiers provided for client: {}", clientId);
            return;
        }

        // Convert BillType map to provider name map
        Map<String, String> providerMappings = new HashMap<>();
        for (Map.Entry<BillType, String> entry : clientIdentifiers.entrySet()) {
            String providerName = mapBillTypeToProviderName(entry.getKey());
            providerMappings.put(providerName, entry.getValue());
        }

        // Use the new method in SyncCoordinatorService
        syncCoordinatorService.startSyncForAllProviders(clientId, providerMappings);

        log.info("Sync requested for {} providers for client: {}",
                providerMappings.size(), clientId);
    }

    /**
     * Trigger sync for specific provider
     */
    public void triggerSyncForProvider(Long clientId, String provider, String accountNumber) {
        log.info("Triggering sync for provider {} for client: {}", provider, clientId);
        syncCoordinatorService.startSync(clientId, provider, accountNumber);
    }


    /**
     * Get all available providers dynamically
     */
    public List<String> getAvailableProviders() {
        // Option 1: Static list (simple)
        return providerRegistryService.getAvailableProviders().stream()
                .map(ProviderRegistryService.ProviderInfo::getName)
                .collect(Collectors.toList());
    }

    /**
     * Get providers with details for admin dashboard
     * * For admin dashboard - we need to query bill-sync-worker or maintain a static list
     */
    public List<ProviderRegistryService.ProviderInfo> getAvailableProvidersWithDetails() {
        return providerRegistryService.getAvailableProviders();
    }

    /**
     * Get provider statistics for dashboard
     */
    public Map<String, Object> getProviderStatistics() {
        return providerRegistryService.getProviderStatistics();
    }

    /**
     * Check if a specific provider is available
     */
    public boolean isProviderAvailable(String providerName) {
        return providerRegistryService.isProviderAvailable(providerName);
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

    private String mapBillTypeToProviderName(BillType billType) {
        return switch (billType) {
            case WATER -> "WATER";
            case ELECTRICITY -> "ELECTRICITY";
            case NETFLIX -> "NETFLIX";
            case CITY -> "CITY";
            case GAZ -> "GAS";
            case INTERNET -> "INTERNET";
            case PHONE -> "PHONE";
            case GYM -> "GYM";
            case FINES -> "AMANDES";
            default -> "OTHER";
        };
    }

    /**
     * Publish aggregation audit event
     */
    private void publishAggregationAudit(
            Long clientId,
            Map<String, Integer> counts,
            Map<String, String> errors) {

        StringBuilder details = new StringBuilder();
        details.append("Bill aggregation summary: ");

        counts.forEach((provider, count) ->
                details.append(String.format("%s=%d bills; ", provider, count)));

        if (!errors.isEmpty()) {
            details.append("Errors: ");
            errors.forEach((provider, error) ->
                    details.append(String.format("%s=%s; ", provider, error)));
        }

        publishAuditEvent("BILLS_AGGREGATED", String.valueOf(clientId), details.toString());
    }

    /**
     * Mask sensitive parts of identifier for logging
     */
    private String maskIdentifier(String identifier) {
        if (identifier == null || identifier.length() < 4) {
            return "***";
        }
        return identifier.substring(0, 2) + "***" + identifier.substring(identifier.length() - 2);
    }

    /**
     * Publish bill update event to Kafka
     */
    private void publishBillUpdateEvent(Long clientId, int billCount) {
        try {
            BillUpdateEvent event = BillUpdateEvent.builder()
                    .clientId(clientId)
                    .billCount(billCount)
                    .timestamp(LocalDateTime.now())
                    .eventType("BILLS_AGGREGATED")
                    .build();

            kafkaTemplate.send(BILL_UPDATE_TOPIC, String.valueOf(clientId), event);
            log.debug("Published bill update event for client: {}", clientId);
        } catch (Exception e) {
            log.error("Failed to publish bill update event: {}", e.getMessage());
        }
    }


}
