package tn.iteam.retryhandlerworker.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;
import tn.iteam.common.events.AuditEvent;
import tn.iteam.retryhandlerworker.dao.RetryLog;
import tn.iteam.retryhandlerworker.dao.RetryQueueEntry;
import tn.iteam.retryhandlerworker.repository.RetryLogRepository;
import tn.iteam.retryhandlerworker.repository.RetryQueueRepository;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * Retry Handler Service
 * Processes retry events for failed operations
 */
@Service
@Slf4j
public class RetryHandlerService {

    private static final String AUDIT_TOPIC = "audit-events";

    private final RetryQueueRepository retryQueueRepository;
    private final RetryLogRepository retryLogRepository;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    public RetryHandlerService(RetryQueueRepository retryQueueRepository, RetryLogRepository retryLogRepository, KafkaTemplate<String, Object> kafkaTemplate, RestTemplate restTemplate, ObjectMapper objectMapper) {
        this.retryQueueRepository = retryQueueRepository;
        this.retryLogRepository = retryLogRepository;
        this.kafkaTemplate = kafkaTemplate;
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * Process retry for a queue entry
     */
    @Transactional
    public void processRetry(RetryQueueEntry entry) {
        long startTime = System.currentTimeMillis();

        log.info("[RETRY-HANDLER] Processing retry for entry: {}, type: {}, attempt: {}/{}",
                entry.getId(), entry.getEventType(), entry.getRetryCount(), entry.getMaxRetries());

        entry.setStatus("PROCESSING");
        entry.setLastRetryAt(LocalDateTime.now());
        retryQueueRepository.save(entry);

        try {
            boolean success = false;

            // Route to appropriate retry handler based on event type
            switch (entry.getEventType().toUpperCase()) {
                case "BILL_SYNC":
                    success = retryBillSync(entry);
                    break;
                case "NOTIFICATION":
                    success = retryNotification(entry);
                    break;
                case "PAYMENT":
                    success = retryPayment(entry);
                    break;
                default:
                    log.warn("[RETRY-HANDLER] Unknown event type: {}", entry.getEventType());
            }

            long duration = System.currentTimeMillis() - startTime;

            if (success) {
                handleRetrySuccess(entry, duration);
            } else {
                handleRetryFailure(entry, "Retry failed", duration);
            }

        } catch (Exception e) {
            long duration = System.currentTimeMillis() - startTime;
            log.error("[RETRY-HANDLER] Error processing retry: {}", entry.getId(), e);
            handleRetryFailure(entry, e.getMessage(), duration);
        }
    }

    /**
     * Retry bill synchronization
     */
    private boolean retryBillSync(RetryQueueEntry entry) {
        try {
            JsonNode eventData = objectMapper.readTree(entry.getOriginalEvent());

            Long clientId = eventData.path("clientId").asLong();
            String provider = eventData.path("provider").asText();
            String accountNumber = eventData.path("accountNumber").asText();

            log.info("[RETRY-HANDLER] Retrying bill sync for client: {}, provider: {}",
                    clientId, provider);

            // Call external provider again
            String providerUrl = getProviderUrl(provider);
            String url = String.format("%s?clientId=%d", providerUrl, clientId);

            if (accountNumber != null && !accountNumber.isEmpty()) {
                url += "&accountNumber=" + accountNumber;
            }

            ResponseEntity<String> response = restTemplate.getForEntity(url, String.class);

            log.info("[RETRY-HANDLER] Bill sync retry successful: {}", response.getStatusCode());

            return response.getStatusCode().is2xxSuccessful();

        } catch (Exception e) {
            log.error("[RETRY-HANDLER] Bill sync retry failed", e);
            return false;
        }
    }

    /**
     * Retry notification sending
     */
    private boolean retryNotification(RetryQueueEntry entry) {
        try {
            JsonNode eventData = objectMapper.readTree(entry.getOriginalEvent());

            log.info("[RETRY-HANDLER] Retrying notification: {}", eventData);

            // Re-publish notification event to Kafka
            kafkaTemplate.send("notification-events", eventData.toString());

            log.info("[RETRY-HANDLER] Notification retry successful");

            return true;

        } catch (Exception e) {
            log.error("[RETRY-HANDLER] Notification retry failed", e);
            return false;
        }
    }

    /**
     * Retry payment processing
     */
    private boolean retryPayment(RetryQueueEntry entry) {
        try {
            JsonNode eventData = objectMapper.readTree(entry.getOriginalEvent());

            log.info("[RETRY-HANDLER] Retrying payment: {}", eventData);

            // Re-publish payment event to Kafka
            kafkaTemplate.send("payment-events", eventData.toString());

            log.info("[RETRY-HANDLER] Payment retry successful");

            return true;

        } catch (Exception e) {
            log.error("[RETRY-HANDLER] Payment retry failed", e);
            return false;
        }
    }

    /**
     * Handle successful retry
     */
    private void handleRetrySuccess(RetryQueueEntry entry, long duration) {
        log.info("[RETRY-HANDLER] Retry successful for entry: {}", entry.getId());

        entry.setStatus("SUCCESS");
        retryQueueRepository.save(entry);

        // Log retry result
        logRetryAttempt(entry, "SUCCESS", null, duration);

        // Publish audit event
        publishAuditEvent(entry, true);
    }

    /**
     * Handle failed retry
     */
    private void handleRetryFailure(RetryQueueEntry entry, String errorMessage, long duration) {
        entry.setRetryCount(entry.getRetryCount() + 1);
        entry.setErrorMessage(errorMessage);

        if (entry.getRetryCount() >= entry.getMaxRetries()) {
            log.error("[RETRY-HANDLER] Max retries exceeded for entry: {}", entry.getId());
            entry.setStatus("FAILED");
        } else {
            log.warn("[RETRY-HANDLER] Retry failed, will retry again: {} (attempt {}/{})",
                    entry.getId(), entry.getRetryCount(), entry.getMaxRetries());
            entry.setStatus("PENDING");

            // Calculate next retry time with exponential backoff
            long backoffSeconds = (long) Math.pow(2, entry.getRetryCount()) * 30; // 30s, 60s, 120s
            entry.setNextRetryAt(LocalDateTime.now().plusSeconds(backoffSeconds));
        }

        retryQueueRepository.save(entry);

        // Log retry result
        logRetryAttempt(entry, "FAILED", errorMessage, duration);

        // Publish audit event
        publishAuditEvent(entry, false);
    }

    /**
     * Log retry attempt
     */
    private void logRetryAttempt(RetryQueueEntry entry, String status, String errorMessage, long duration) {
        RetryLog retryLog = RetryLog.builder()
                .retryQueueId(entry.getId())
                .eventType(entry.getEventType())
                .retryAttempt(entry.getRetryCount())
                .status(status)
                .errorMessage(errorMessage)
                .durationMs(duration)
                .build();

        retryLogRepository.save(retryLog);
    }

    /**
     * Publish audit event
     */
    private void publishAuditEvent(RetryQueueEntry entry, boolean success) {
        try {
            AuditEvent audit = AuditEvent.builder()
                    .action(success ? "RETRY_SUCCESS" : "RETRY_FAILED")
                    .username("system")
                    .timestamp(LocalDateTime.now())
                    .details(String.format("Retry %s for %s (attempt %d/%d)",
                            success ? "succeeded" : "failed",
                            entry.getEventType(),
                            entry.getRetryCount(),
                            entry.getMaxRetries()))
                    .serviceName("retry-handler-worker")
                    .build();

            kafkaTemplate.send(AUDIT_TOPIC, "system", audit);

            log.debug("[RETRY-HANDLER] Published audit event");
        } catch (Exception e) {
            log.error("[RETRY-HANDLER] Failed to publish audit event", e);
        }
    }

    /**
     * Get provider URL based on provider name
     */
    private String getProviderUrl(String provider) {
        return switch (provider.toUpperCase()) {
            case "WATER" -> "http://localhost:9008/api/water/bills";
            case "ELECTRICITY" -> "http://localhost:9009/api/electricity/bills";
            default -> throw new IllegalArgumentException("Unknown provider: " + provider);
        };
    }

    /**
     * Log retry event for ELK
     */
    public void logRetryEventForELK(RetryQueueEntry entry, String status, long duration) {
        try {
            log.info("[RETRY-EVENT] {}",
                    objectMapper.writeValueAsString(Map.of(
                            "eventType", "RETRY_PROCESSED",
                            "retryQueueId", entry.getId(),
                            "retryEventType", entry.getEventType(),
                            "retryAttempt", entry.getRetryCount(),
                            "maxRetries", entry.getMaxRetries(),
                            "status", status,
                            "durationMs", duration,
                            "timestamp", LocalDateTime.now()
                    )));
        } catch (Exception e) {
            log.warn("[RETRY-HANDLER] Failed to log event as JSON", e);
        }
    }
}
