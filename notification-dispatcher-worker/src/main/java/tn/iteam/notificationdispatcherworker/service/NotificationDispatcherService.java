package tn.iteam.notificationdispatcherworker.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.iteam.common.events.AuditEvent;
import tn.iteam.common.events.NotificationCreatedEvent;
import tn.iteam.common.events.NotificationEvent;
import tn.iteam.common.events.RetryEvent;
import tn.iteam.common.model.NotificationType;
import tn.iteam.common.dto.NotificationResult;
import tn.iteam.notificationdispatcherworker.client.INotificationChannel;
import tn.iteam.notificationdispatcherworker.dao.DeliveryStatus;
import tn.iteam.notificationdispatcherworker.dao.NotificationDispatch;
import tn.iteam.notificationdispatcherworker.repository.NotificationDispatchRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;


/**
 * Service for dispatching notifications via various channels
 * Handles external provider calls and publishes sync events
 */
@Service
@Slf4j
public class NotificationDispatcherService {

    private static final int MAX_RETRY_ATTEMPTS = 3;

    @Value("${kafka.topics.audit-events:audit-events}")
    private  String AUDIT_TOPIC;
    @Value("${kafka.topics.notification-created-events:notification-created-events}")
    private String notificationCreatedTopic;

    @Value("${kafka.topics.retry-events:retry-events}")
    private String RETRY_TOPIC;
    private final NotificationDispatchRepository dispatchRepository;
    private final List<INotificationChannel> notificationChannels;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public NotificationDispatcherService(NotificationDispatchRepository dispatchRepository, List<INotificationChannel> notificationChannels, KafkaTemplate<String, Object> kafkaTemplate, ObjectMapper objectMapper) {
        this.dispatchRepository = dispatchRepository;
        this.notificationChannels = notificationChannels;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;

        log.info("NotificationDispatcherService initialized with {} channels",
                notificationChannels.size());
        notificationChannels.forEach(channel ->
                log.info("  - {} (available: {})", channel.getChannelName(), channel.isAvailable())
        );
    }

    /**
     * Dispatch notification to appropriate channel
     */
    @Transactional
    public void dispatchNotification(NotificationEvent event) {
        log.info("[NOTIFICATION-DISPATCHER] Processing Dispatching notification - Client: {}, Type: {}",
                event.getClientId(), event.getType());

        // Create dispatch record
        NotificationDispatch dispatch = createDispatchRecord(event);


        try {
            // Determine channel (EMAIL by default)
            String channel = event.getChannel() != null ? event.getChannel() : "EMAIL";

            // Select appropriate notification channel
            INotificationChannel notificationChannel = selectChannel(channel);

            if (notificationChannel == null || !notificationChannel.isAvailable()) {
                throw new IllegalStateException(
                        "Notification channel not available: " + channel);
            }

            log.info("[NOTIFICATION-DISPATCHER] Using channel: {} for notification to client: {}",
                    channel, event.getClientId());

            // Send notification with circuit breaker
            NotificationResult result = sendWithCircuitBreaker(
                    notificationChannel,
                    event,
                    dispatch.getChannel()
            );

            // Handle result
            if (result.isSuccess()) {
                handleSuccessfulDispatch(dispatch, result, event);
            } else {
                handleFailedDispatch(dispatch, result, event);
            }

        } catch (Exception e) {
            log.error("[NOTIFICATION-DISPATCHER] Error dispatching notification: {}",
                    dispatch.getId(), e);
            handleDispatchException(dispatch, e, event);
        }
    }

    /**
     * Send notification with circuit breaker based on channel
     */
    private NotificationResult sendWithCircuitBreaker(
            INotificationChannel channel,
            NotificationEvent event,
            String channelName) {

        return switch (channelName.toUpperCase()) {
            case "EMAIL" -> sendEmailWithCircuitBreaker(channel, event);
            case "SMS" -> sendSmsWithCircuitBreaker(channel, event);
            case "PUSH" -> sendPushWithCircuitBreaker(channel, event);
            default -> channel.send(event.getClientId(), event.getMessage(), event.getType());
        };
    }

    @CircuitBreaker(name = "emailProvider", fallbackMethod = "sendEmailFallback")
    @Retry(name = "emailProvider")
    private NotificationResult sendEmailWithCircuitBreaker(
            INotificationChannel channel,
            NotificationEvent event) {
        return channel.send(event.getClientId(), event.getMessage(), event.getType());
    }

    @CircuitBreaker(name = "smsProvider", fallbackMethod = "sendSmsFallback")
    @Retry(name = "smsProvider")
    private NotificationResult sendSmsWithCircuitBreaker(
            INotificationChannel channel,
            NotificationEvent event) {
        return channel.send(event.getClientId(), event.getMessage(), event.getType());
    }

    @CircuitBreaker(name = "pushProvider", fallbackMethod = "sendPushFallback")
    @Retry(name = "pushProvider")
    private NotificationResult sendPushWithCircuitBreaker(
            INotificationChannel channel,
            NotificationEvent event) {
        return channel.send(event.getClientId(), event.getMessage(), event.getType());
    }

    // Fallback methods
    private NotificationResult sendEmailFallback(INotificationChannel channel, NotificationEvent event, Exception e) {
        log.warn("[DISPATCHER] Email circuit breaker fallback triggered: {}", e.getMessage());
        return createFallbackResult("EMAIL", e);
    }

    private NotificationResult sendSmsFallback(INotificationChannel channel, NotificationEvent event, Exception e) {
        log.warn("[DISPATCHER] SMS circuit breaker fallback triggered: {}", e.getMessage());
        return createFallbackResult("SMS", e);
    }

    private NotificationResult sendPushFallback(INotificationChannel channel, NotificationEvent event, Exception e) {
        log.warn("[DISPATCHER] Push circuit breaker fallback triggered: {}", e.getMessage());
        return createFallbackResult("PUSH", e);
    }

    private NotificationResult createFallbackResult(String channel, Exception e) {
        return NotificationResult.builder()
                .success(false)
                .channel(channel)
                .errorMessage("Circuit breaker open: " + e.getMessage())
                .retriable(true)
                .build();
    }



    /**
     * Create initial dispatch record
     */
    private NotificationDispatch createDispatchRecord(NotificationEvent event) {
        NotificationDispatch dispatch = new NotificationDispatch();
        dispatch.setClientId(event.getClientId());
        dispatch.setMessage(event.getMessage());
        dispatch.setType(event.getType());
        dispatch.setChannel(event.getChannel() != null ? event.getChannel() : "EMAIL");
        dispatch.setStatus(DeliveryStatus.PENDING);
        dispatch.setRelatedEntityId(event.getRelatedEntityId());
        dispatch.setRelatedEntityType(event.getRelatedEntityType());
        dispatch.setCreatedAt(LocalDateTime.now());

        return dispatchRepository.save(dispatch);
    }


    /**
     * Select notification channel
     */
    private INotificationChannel selectChannel(String channelName) {
        return notificationChannels.stream()
                .filter(channel -> channel.getChannelName().equalsIgnoreCase(channelName))
                .filter(INotificationChannel::isAvailable)
                .findFirst()
                .orElse(null);
    }

    /**
     * Handle successful notification dispatch
     */
    private void handleSuccessfulDispatch(
            NotificationDispatch dispatch,
            NotificationResult result,
            NotificationEvent event) {

        log.info("[NOTIFICATION-DISPATCHER] Notification sent successfully - ID: {}, MessageID: {}",
                dispatch.getId(), result.getMessageId());

        // Update dispatch record
        dispatch.setStatus(DeliveryStatus.SENT);
        dispatch.setSentAt(LocalDateTime.now());
        dispatch.setProviderName(result.getProviderName());
        dispatch.setProviderMessageId(result.getMessageId());
        dispatchRepository.save(dispatch);

        // Publish notification-created event for API Service
        publishNotificationCreatedEvent(dispatch, result, event);

        // Publish audit event
        publishAuditEvent(
                "NOTIFICATION_SENT",
                String.valueOf(event.getClientId()),
                String.format("Notification sent successfully - Type: %s, Channel: %s, Provider: %s",
                        event.getType(),
                        result.getChannel(),
                        result.getProviderName())
        );

        // Log for ELK
        logNotificationSuccess(dispatch, result);
    }

    /**
     * Handle failed notification dispatch
     */
    private void handleFailedDispatch(
            NotificationDispatch dispatch,
            NotificationResult result,
            NotificationEvent event) {

        log.warn("[NOTIFICATION-DISPATCHER] Notification failed - ID: {}, Reason: {}",
                dispatch.getId(), result.getErrorMessage());

        // Update dispatch record
        dispatch.setStatus(DeliveryStatus.FAILED);
        dispatch.setErrorMessage(result.getErrorMessage());
        dispatch.setRetryCount(dispatch.getRetryCount() + 1);
        dispatchRepository.save(dispatch);

        // Publish retry event if retriable
        if (result.isRetriable() && dispatch.getRetryCount() < MAX_RETRY_ATTEMPTS) {
            dispatch.setStatus(DeliveryStatus.RETRY);
            dispatchRepository.save(dispatch);
            publishRetryEvent(event, result.getErrorMessage());
        }

        // Publish audit event
        publishAuditEvent(
                "NOTIFICATION_FAILED",
                String.valueOf(event.getClientId()),
                String.format("Notification failed - Type: %s, Reason: %s",
                        event.getType(),
                        result.getErrorMessage())
        );
    }

    /**
     * Handle dispatch exception
     */
    private void handleDispatchException(
            NotificationDispatch dispatch,
            Exception e,
            NotificationEvent event) {

        log.error("[NOTIFICATION-DISPATCHER] Exception during dispatch: {}",
                dispatch.getId(), e);

        // Update dispatch record
        dispatch.setStatus(DeliveryStatus.FAILED);
        dispatch.setErrorMessage(e.getMessage());
        dispatch.setRetryCount(dispatch.getRetryCount() + 1);
        dispatchRepository.save(dispatch);

        // Publish retry event
        if (dispatch.getRetryCount() < MAX_RETRY_ATTEMPTS) {
            dispatch.setStatus(DeliveryStatus.RETRY);
            dispatchRepository.save(dispatch);
            publishRetryEvent(event, e.getMessage());
        }

        // Publish audit event
        publishAuditEvent(
                "NOTIFICATION_ERROR",
                String.valueOf(event.getClientId()),
                String.format("Notification error - Type: %s, Error: %s",
                        event.getType(),
                        e.getMessage())
        );
    }

    /**
     *  Publish notification-created event for API Service sync
     */
    private void publishNotificationCreatedEvent(
            NotificationDispatch dispatch,
            NotificationResult result,
            NotificationEvent originalEvent) {
        try {
            NotificationCreatedEvent event = NotificationCreatedEvent.builder()
                    .dispatchId(dispatch.getId())
                    .clientId(dispatch.getClientId())
                    .message(dispatch.getMessage())
                    .notificationType(dispatch.getType())
                    .channel(dispatch.getChannel())
                    .sent(result.isSuccess())
                    .providerMessageId(result.getMessageId())
                    .relatedEntityId(dispatch.getRelatedEntityId())
                    .relatedEntityType(dispatch.getRelatedEntityType())
                    .sentAt(dispatch.getSentAt())
                    .timestamp(LocalDateTime.now())
                    .build();

            kafkaTemplate.send(notificationCreatedTopic, String.valueOf(dispatch.getClientId()), event);
            log.debug("[NOTIFICATION-DISPATCHER] Published notification-created event for API sync - Client: {}",
                    dispatch.getClientId());
        } catch (Exception e) {
            log.error("[NOTIFICATION-DISPATCHER] Failed to publish notification-created event", e);
        }
    }

    /**
     * Publish retry event to Kafka
     */
    private void publishRetryEvent(NotificationEvent event, String errorMessage) {
        try {
            RetryEvent retryEvent = RetryEvent.builder()
                    .eventType("NOTIFICATION")
                    .originalEvent(objectMapper.writeValueAsString(event))
                    .errorMessage(errorMessage)
                    .retryCount(0)
                    .maxRetries(MAX_RETRY_ATTEMPTS)
                    .timestamp(LocalDateTime.now())
                    .build();

            kafkaTemplate.send(RETRY_TOPIC, String.valueOf(event.getClientId()), retryEvent);
            log.debug("[NOTIFICATION-DISPATCHER] Published retry event - Client: {}", event.getClientId());
        } catch (Exception e) {
            log.error("[NOTIFICATION-DISPATCHER] Failed to publish retry event", e);
        }
    }

    /**
     * Publish audit event to Kafka
     */
    private void publishAuditEvent(String action, String username, String details) {
        try {
            AuditEvent audit = AuditEvent.builder()
                    .action(action)
                    .username(username)
                    .timestamp(LocalDateTime.now())
                    .details(details)
                    .serviceName("notification-dispatcher-worker")
                    .build();

            kafkaTemplate.send(AUDIT_TOPIC, username, audit);
            log.debug("[NOTIFICATION-DISPATCHER] Published audit event: {}", action);
        } catch (Exception e) {
            log.error("[NOTIFICATION-DISPATCHER] Failed to publish audit event", e);
        }
    }

    /**
     * Log notification success for ELK
     */
    private void logNotificationSuccess(NotificationDispatch dispatch, NotificationResult result) {
        try {
            Map<String, Object> logData = Map.of(
                    "eventType", "NOTIFICATION_SUCCESS",
                    "dispatchId", dispatch.getId(),
                    "clientId", dispatch.getClientId(),
                    "channel", result.getChannel(),
                    "provider", result.getProviderName(),
                    "providerMessageId", result.getMessageId() != null ? result.getMessageId() : "",
                    "notificationType", dispatch.getType(),
                    "sentAt", dispatch.getSentAt()
            );

            log.info("[NOTIFICATION-DISPATCHER] NOTIFICATION_SUCCESS: {}", objectMapper.writeValueAsString(logData));
        } catch (Exception e) {
            log.warn("[NOTIFICATION-DISPATCHER] Failed to log notification success as JSON", e);
        }
    }
}
