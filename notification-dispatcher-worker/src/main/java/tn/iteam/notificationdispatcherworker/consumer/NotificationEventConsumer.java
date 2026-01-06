package tn.iteam.notificationdispatcherworker.consumer;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;
import tn.iteam.common.events.NotificationEvent;
import tn.iteam.notificationdispatcherworker.service.NotificationDispatcherService;

import java.util.Map;


/**
 * Kafka consumer for notification events
 * Listens to 'notification-events' topic and dispatches notifications
 */
@Component
@Slf4j
public class NotificationEventConsumer {

    private final NotificationDispatcherService dispatcherService;
    private final ObjectMapper objectMapper;

    public NotificationEventConsumer(NotificationDispatcherService dispatcherService, ObjectMapper objectMapper) {
        this.dispatcherService = dispatcherService;
        this.objectMapper = objectMapper;
    }

    /**
     * Consume notification events from Kafka
     */
    @KafkaListener(
            topics = "${kafka.topics.notification-events:notification-events}",
            groupId = "${spring.kafka.consumer.group-id}",
            containerFactory = "kafkaListenerContainerFactory"
    )
    public void consumeNotificationEvent(
            @Payload NotificationEvent event,
            @Header(KafkaHeaders.RECEIVED_KEY) String key,
            @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
            @Header(KafkaHeaders.OFFSET) long offset,
            Acknowledgment acknowledgment) {

        log.info("=== Notification Event Received ===");
        log.info("Key: {}, Partition: {}, Offset: {}", key, partition, offset);
        log.info("Client: {}, Type: {}, Channel: {}",
                event.getClientId(),
                event.getType(),
                event.getChannel());

        try {
            // Log event for ELK
            logEventForELK(event, partition, offset);

            // Dispatch notification
            dispatcherService.dispatchNotification(event);

            // Acknowledge message
            acknowledgment.acknowledge();

            log.info("Notification dispatched successfully - Client: {}, Type: {}",
                    event.getClientId(), event.getType());

        } catch (Exception e) {
            log.error("Error dispatching notification - Client: {}, Type: {}",
                    event.getClientId(), event.getType(), e);

            // Don't acknowledge - will be reprocessed or sent to DLQ
            throw new RuntimeException("Notification dispatch failed", e);
        }
    }

    /**
     * Log event in JSON format for ELK
     */
    private void logEventForELK(NotificationEvent event, int partition, long offset) {
        try {
            log.info("NOTIFICATION_EVENT_CONSUMED: {}",
                    objectMapper.writeValueAsString(Map.of(
                            "eventType", "NOTIFICATION_EVENT_CONSUMED",
                            "clientId", event.getClientId(),
                            "notificationType", event.getType(),
                            "channel", event.getChannel() != null ? event.getChannel() : "EMAIL",
                            "relatedEntity", event.getRelatedEntityType(),
                            "relatedEntityId", event.getRelatedEntityId() != null ? event.getRelatedEntityId() : 0,
                            "kafkaPartition", partition,
                            "kafkaOffset", offset,
                            "timestamp", event.getTimestamp()
                    )));
        } catch (Exception e) {
            log.warn("Failed to log event as JSON", e);
        }
    }
}
