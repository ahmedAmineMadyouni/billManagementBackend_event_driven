package tn.iteam.retryhandlerworker.consumer;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;
import tn.iteam.common.events.RetryEvent;
import tn.iteam.retryhandlerworker.dao.RetryQueueEntry;
import tn.iteam.retryhandlerworker.repository.RetryQueueRepository;
import tn.iteam.retryhandlerworker.service.RetryHandlerService;


import java.time.LocalDateTime;
import java.util.Map;

/**
 * Kafka consumer for retry-events
 * Queues failed operations for retry
 */
@Component
@Slf4j
public class RetryEventConsumer {

    private final RetryQueueRepository retryQueueRepository;
    private final RetryHandlerService retryHandlerService;
    private final ObjectMapper objectMapper;

    public RetryEventConsumer(
            RetryQueueRepository retryQueueRepository,
            RetryHandlerService retryHandlerService,
            ObjectMapper objectMapper) {
        this.retryQueueRepository = retryQueueRepository;
        this.retryHandlerService = retryHandlerService;
        this.objectMapper = objectMapper;
    }

    /**
     * Consume retry events
     */
    @KafkaListener(
            topics = "${kafka.topics.retry-events:retry-events}",
            groupId = "${spring.kafka.consumer.group-id}",
            containerFactory = "kafkaListenerContainerFactory"
    )
    public void consumeRetryEvent(
            @Payload RetryEvent event,
            @Header(KafkaHeaders.RECEIVED_KEY) String key,
            @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
            @Header(KafkaHeaders.OFFSET) long offset,
            Acknowledgment acknowledgment) {

        log.info("=== Retry Event Received ===");
        log.info("Key: {}, Partition: {}, Offset: {}", key, partition, offset);
        log.info("Event Type: {}, Retry Count: {}/{}",
                event.getEventType(), event.getRetryCount(), event.getMaxRetries());

        try {
            // Log event for ELK
            logEventForELK(event, partition, offset);

            // Create retry queue entry
            RetryQueueEntry queueEntry = RetryQueueEntry.builder()
                    .eventType(event.getEventType())
                    .originalEvent(event.getOriginalEvent())
                    .errorMessage(event.getErrorMessage())
                    .retryCount(event.getRetryCount())
                    .maxRetries(event.getMaxRetries())
                    .status("PENDING")
                    .nextRetryAt(calculateNextRetryTime(event.getRetryCount()))
                    .build();

            RetryQueueEntry savedEntry = retryQueueRepository.save(queueEntry);

            log.info("[RETRY-HANDLER] Queued retry entry: {}", savedEntry.getId());

            // Process retry immediately if it's the first attempt
            if (event.getRetryCount() == 0) {
                log.info("[RETRY-HANDLER] Processing retry immediately");
                retryHandlerService.processRetry(savedEntry);
            } else {
                log.info("[RETRY-HANDLER] Retry scheduled for: {}", queueEntry.getNextRetryAt());
            }

            // Acknowledge message
            if (acknowledgment != null) {
                acknowledgment.acknowledge();
            }

            log.info("Retry event processed successfully - Type: {}", event.getEventType());

        } catch (Exception e) {
            log.error("Error processing retry event - Type: {}", event.getEventType(), e);

            // Don't acknowledge - message will be reprocessed
            throw new RuntimeException("Retry event processing failed", e);
        }
    }

    /**
     * Calculate next retry time with exponential backoff
     */
    private LocalDateTime calculateNextRetryTime(int retryCount) {
        // Exponential backoff: 30s, 60s, 120s, 240s
        long backoffSeconds = (long) Math.pow(2, retryCount) * 30;
        return LocalDateTime.now().plusSeconds(backoffSeconds);
    }

    /**
     * Log event in JSON format for ELK
     */
    private void logEventForELK(RetryEvent event, int partition, long offset) {
        try {
            log.info("RETRY_EVENT_CONSUMED: {}",
                    objectMapper.writeValueAsString(Map.of(
                            "eventType", "RETRY_EVENT_CONSUMED",
                            "retryEventType", event.getEventType(),
                            "retryCount", event.getRetryCount(),
                            "maxRetries", event.getMaxRetries(),
                            "errorMessage", event.getErrorMessage() != null ? event.getErrorMessage() : "",
                            "kafkaPartition", partition,
                            "kafkaOffset", offset,
                            "timestamp", event.getTimestamp()
                    )));
        } catch (Exception e) {
            log.warn("Failed to log event as JSON", e);
        }
    }
}
