package tn.iteam.notificationapiservice.consumer;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;
import tn.iteam.common.events.NotificationCreatedEvent;
import tn.iteam.notificationapiservice.service.NotificationSyncService;

import java.util.Map;

/**
 * Kafka consumer for notification-created-events
 * Syncs notifications from Dispatcher Worker to API Service database
 *
 * This enables database-per-service pattern:
 * - Dispatcher creates and sends notifications
 * - API Service maintains user-facing notification history
 */
@Component
@Slf4j
public class NotificationCreatedConsumer {

    private final NotificationSyncService syncService;
    private final ObjectMapper objectMapper;

    public NotificationCreatedConsumer(NotificationSyncService syncService, ObjectMapper objectMapper) {
        this.syncService = syncService;
        this.objectMapper = objectMapper;
    }

    /**
     * Consume notification-created events from Dispatcher Worker
     */
    @KafkaListener(
            topics = "${kafka.topics.notification-created-events:notification-created-events}",
            groupId = "${spring.kafka.consumer.group-id}",
            containerFactory = "kafkaListenerContainerFactory"
    )
    public void consumeNotificationCreated(
            @Payload NotificationCreatedEvent event,
            @Header(KafkaHeaders.RECEIVED_KEY) String key,
            @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
            @Header(KafkaHeaders.OFFSET) long offset,
            Acknowledgment acknowledgment) {

        log.info("=== Notification Created Event Received ===");
        log.info("Key: {}, Partition: {}, Offset: {}", key, partition, offset);
        log.info("Client: {}, Type: {}, Sent: {}",
                event.getClientId(),
                event.getNotificationType(),
                event.getSent());

        try {
            // Log event for ELK
            logEventForELK(event, partition, offset);

            // Sync notification to API database
            syncService.syncNotificationFromDispatcher(event);

            // Acknowledge message
            acknowledgment.acknowledge();

            log.info("[NOTIFICATION-API] Notification synced successfully - Client: {}, Type: {}",
                    event.getClientId(), event.getNotificationType());

        } catch (Exception e) {
            log.error("[NOTIFICATION-API] Error syncing notification - Client: {}, Type: {}",
                    event.getClientId(), event.getNotificationType(), e);

            // Don't acknowledge - will be reprocessed
            throw new RuntimeException("Notification sync failed", e);
        }
    }

    /**
     * Log event in JSON format for ELK
     */
    private void logEventForELK(NotificationCreatedEvent event, int partition, long offset) {
        try {
            log.info("NOTIFICATION_CREATED_EVENT_CONSUMED: {}",
                    objectMapper.writeValueAsString(Map.of(
                            "eventType", "NOTIFICATION_CREATED_EVENT_CONSUMED",
                            "dispatchId", event.getDispatchId() != null ? event.getDispatchId() : 0,
                            "clientId", event.getClientId(),
                            "notificationType", event.getNotificationType(),
                            "channel", event.getChannel(),
                            "sent", event.getSent(),
                            "kafkaPartition", partition,
                            "kafkaOffset", offset,
                            "timestamp", event.getTimestamp()
                    )));
        } catch (Exception e) {
            log.warn("[NOTIFICATION-API] Failed to log event as JSON", e);
        }
    }
}
