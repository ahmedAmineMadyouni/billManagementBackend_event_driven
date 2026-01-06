package tn.iteam.billsyncworker.consumer;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;
import tn.iteam.billsyncworker.dto.SyncResultDTO;
import tn.iteam.billsyncworker.service.BillSyncService;
import tn.iteam.common.events.BillUpdateEvent;

import java.util.HashMap;
import java.util.Map;

/**
 * Kafka consumer for bill-update-events
 * Triggers synchronization with external providers
 */
@Component
@Slf4j
public class BillUpdateEventConsumer {

    private final BillSyncService billSyncService;
    private final ObjectMapper objectMapper;



    public BillUpdateEventConsumer(BillSyncService billSyncService, ObjectMapper objectMapper) {
        this.billSyncService = billSyncService;
        this.objectMapper = objectMapper;
    }

    /**
     * Consume bill update events
     * Event types: SYNC_REQUEST, REFRESH_BILLS
     */
    @KafkaListener(
            topics = "${kafka.topics.bill-update-events:bill-update-events}",
            groupId = "${spring.kafka.consumer.group-id}",
            containerFactory = "kafkaListenerContainerFactory"
    )
    public void consumeBillUpdateEvent(
            @Payload BillUpdateEvent event,
            @Header(KafkaHeaders.RECEIVED_KEY) String key,
            @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
            @Header(KafkaHeaders.OFFSET) long offset,
            Acknowledgment acknowledgment) {

        log.info("=== Bill Update Event Received ===");
        log.info("Key: {}, Partition: {}, Offset: {}", key, partition, offset);
        log.info("Client ID: {}, Event Type: {}, Provider: {}",
                event.getClientId(), event.getEventType(), event.getProvider());

        try {
            // Log event for ELK
            logEventForELK(event, partition, offset);

            // Validate event
            if (!event.isValidSyncRequest()) {
                log.error("Invalid sync request event: {}", event);
                throw new IllegalArgumentException("Invalid sync request event");
            }

            // Determine what type of sync is requested
            // Handle different event types
            if ("SYNC_ALL".equals(event.getEventType())) {
                handleSyncAllProviders(event);
            } else if ("SYNC_REQUEST".equals(event.getEventType())) {
                handleSyncSpecificProvider(event);
            } else if ("SYNC_FORWARDED".equals(event.getEventType())) {
                log.info("Sync forwarded event, ignoring");
                // Just acknowledge and do nothing
            } else {
                log.warn("Unhandled event type: {}", event.getEventType());
            }

            if (acknowledgment != null) {
                acknowledgment.acknowledge();
            }

            log.info("Bill update event processed successfully - Client: {}, Event: {}",
                    event.getClientId(),event.getEventType());

        } catch (Exception e) {
            log.error("Error processing bill update event - Client: {}", event.getClientId(), e);

            // Don't acknowledge - message will be reprocessed
            throw new RuntimeException("Bill sync failed", e);
        }
    }

    private void handleSyncAllProviders(BillUpdateEvent event) {
        log.info("Handling SYNC_ALL for client: {}", event.getClientId());

        // This would need configuration of which providers the client has
        // For now, sync all available providers
        if (event.getProviderMappings() == null || event.getProviderMappings().isEmpty()) {
            log.error("No provider mappings in SYNC_ALL event for client: {}", event.getClientId());
            return;
        }
        int totalProcessed = 0;
        int failed = 0;

        for (Map.Entry<String,String> entry : event.getProviderMappings().entrySet()) {
            String provider = entry.getKey();
            String accountNumber = entry.getValue();

            try {
                log.info("Syncing provider {} for client {}", provider, event.getClientId());

                SyncResultDTO result = billSyncService.syncBillsForClient(
                        event.getClientId(),
                        accountNumber,
                        provider
                );

                // Log result
                billSyncService.logSyncEventForELK(event.getClientId(), provider, result);

                if (result.getSuccess()) {
                    totalProcessed++;
                    log.info("Successfully synced {} bills from {}",
                            result.getBillsSynced(), provider);
                } else {
                    failed++;
                    log.error("Failed to sync provider {}: {}", provider, result.getErrorMessage());
                }
            } catch (Exception e) {
                failed++;
                log.error("Error syncing provider {} for client {}: {}",
                        provider, event.getClientId(), e.getMessage(), e);
            }
        }
        log.info("SYNC_ALL completed for client {} - Success: {}, Failed: {}",
                event.getClientId(), totalProcessed, failed);
    }

    private void handleSyncSpecificProvider(BillUpdateEvent event) {
        log.info("Handling SYNC_REQUEST for client: {}, provider: {}",
                event.getClientId(), event.getProvider());

        String provider = event.getProvider();
        String accountNumber = event.getAccountNumber();

        // Validate identifier based on provider type
        if (!validateIdentifier(provider, accountNumber, event.getIdentifierType())) {
            log.error("Invalid identifier for provider {}: {}", provider, accountNumber);
            throw new IllegalArgumentException(
                    String.format("Invalid identifier '%s' for provider %s",
                            accountNumber, provider));
        }

        SyncResultDTO result = billSyncService.syncBillsForClient(
                event.getClientId(),
                accountNumber,
                provider
        );

        // Log result
        billSyncService.logSyncEventForELK(event.getClientId(), provider, result);

        if (!result.getSuccess()) {
            throw new RuntimeException("Sync failed: " + result.getErrorMessage());
        }

        log.info("Successfully synced {} bills from {} for client {}",
                result.getBillsSynced(), provider, event.getClientId());

    }

    /**
     * Validate client identifier based on provider type
     */
    private boolean validateIdentifier(String provider, String identifier, String identifierType) {
        if (identifier == null || identifier.trim().isEmpty()) {
            return false;
        }

        // Basic validation based on identifier type
        if ("CIN".equalsIgnoreCase(identifierType)) {
            // CIN: 8 digits
            return identifier.matches("\\d{8}");
        } else if ("CONTRACT".equalsIgnoreCase(identifierType)) {
            // Contract: 9 digits
            return identifier.matches("\\d{9}");
        } else if ("EMAIL".equalsIgnoreCase(identifierType)) {
            // Email pattern
            return identifier.matches("^[A-Za-z0-9+_.-]+@(.+)$");
        } else if ("TAX_ID".equalsIgnoreCase(identifierType)) {
            // Tax ID: 10 digits
            return identifier.matches("\\d{10}");
        } else if ("PHONE_NUMBER".equalsIgnoreCase(identifierType)) {
            // Phone number: 8 digits starting with 2, 5, 9
            return identifier.matches("^[259]\\d{7}$");
        }

        // For unknown types, basic non-empty check
        return !identifier.trim().isEmpty();
    }


    /**
     * Determine provider from event
     * Default to WATER if not specified
     */
    private String determineProvider(BillUpdateEvent event) {
        // Logic to determine provider from event
        // Could be based on eventType, or a provider field in the event
        // Use the provider from the event if available
        if (event.getProvider() != null && !event.getProvider().isEmpty()) {
            return event.getProvider();
        }

        // Default based on event type
        if ("SYNC_ALL".equals(event.getEventType())) {
            return "ALL";
        }

        // Default to WATER if not specified
        return "WATER"; // TODO: Extract from event
    }

    /**
     * Log event in JSON format for ELK
     */
    private void logEventForELK(BillUpdateEvent event, int partition, long offset) {
        try {
            Map<String, Object> logData = new HashMap<>();
            logData.put("eventType", "BILL_UPDATE_EVENT_CONSUMED");
            logData.put("clientId", event.getClientId());
            logData.put("billUpdateEventType", event.getEventType());
            logData.put("provider", event.getProvider());
            logData.put("requestedBy", event.getRequestedBy());
            logData.put("reason", event.getReason());
            logData.put("kafkaPartition", partition);
            logData.put("kafkaOffset", offset);
            logData.put("timestamp", event.getTimestamp());
            // Don't log sensitive account numbers
            if (event.getAccountNumber() != null) {
                logData.put("accountNumber", maskSensitiveInfo(event.getAccountNumber()));
            }

            log.info("BILL_UPDATE_EVENT_CONSUMED: {}", objectMapper.writeValueAsString(logData));

        } catch (Exception e) {
            log.warn("Failed to log event as JSON", e);
        }
    }

    private String maskSensitiveInfo(String info) {
        if (info == null || info.length() < 4) return "***";
        return info.substring(0, 2) + "***" + info.substring(info.length() - 2);
    }

    // This method is called but not defined - add it:
    private void handleSyncForwarded(BillUpdateEvent event) {
        log.info("Handling SYNC_FORWARDED event for client: {}", event.getClientId());
        // For now, just log it. This could be used for retry logic or other purposes.
    }
}
