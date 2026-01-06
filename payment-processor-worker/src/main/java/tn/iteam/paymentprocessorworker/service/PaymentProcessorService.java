package tn.iteam.paymentprocessorworker.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.iteam.common.dto.PaymentResponse;
import tn.iteam.common.events.AuditEvent;
import tn.iteam.common.events.NotificationEvent;
import tn.iteam.common.events.PaymentStatusUpdateEvent;
import tn.iteam.common.model.PaymentMethod;
import tn.iteam.common.events.PaymentEvent;
import tn.iteam.common.model.PaymentStatus;
import tn.iteam.paymentprocessorworker.client.IPaymentProviderClient;
import tn.iteam.paymentprocessorworker.dao.PaymentProcessingLog;
import tn.iteam.paymentprocessorworker.repository.PaymentProcessingLogRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Payment processing service
 * Handles payment logic with external provider integration
 */
@Service
@Slf4j
public class PaymentProcessorService {

    private static final String NOTIFICATION_TOPIC = "notification-events";
    private static final String AUDIT_TOPIC = "audit-events";
    private static final String PAYMENT_STATUS_TOPIC = "payment-status-updates";
    private static final int MAX_RETRY_ATTEMPTS = 3;

    private final PaymentProcessingLogRepository processingLogRepository;
    private final List<IPaymentProviderClient> paymentClients;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public PaymentProcessorService(PaymentProcessingLogRepository paymentProcessingLogRepository, List<IPaymentProviderClient> paymentClients, KafkaTemplate<String, Object> kafkaTemplate, ObjectMapper objectMapper) {
        this.processingLogRepository = paymentProcessingLogRepository;
        this.paymentClients = paymentClients;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        log.info("PaymentProcessorService initialized with {} payment clients",
                paymentClients.size());
    }

    /**
     * Process payment with circuit breaker and retry
     */
    @Transactional
    @CircuitBreaker(name = "paymentProvider", fallbackMethod = "processPaymentFallback")
    @Retry(name = "paymentProvider")
    public void processPayment(PaymentEvent event) {
        log.info("[PAYMENT-PROCESSOR] Processing payment: {}, provider : {}", event.getPaymentId(), event.getProviderType());

        // ✅ CRITICAL: Validate providerType is present
        if (event.getProviderType() == null || event.getProviderType().isEmpty()) {
            throw new IllegalArgumentException(
                    "Provider type is required for payment processing");
        }

        // Create or get payment processing log
        PaymentProcessingLog processingLog = getOrCreateProcessingLog(event);

        try {
            // Update status to PROCESSING
            processingLog.setStatus(PaymentStatus.PROCESSING);
            processingLog.setProviderName(event.getProviderType()); // ✅ Store provider type
            processingLogRepository.save(processingLog);

            // Notify payment-service about status change
            publishStatusUpdate(processingLog, null, "Payment processing started");

            // Select appropriate payment client
            IPaymentProviderClient paymentClient = selectPaymentClientByProvider(event.getProviderType());

            if (paymentClient == null) {
                throw new IllegalStateException(
                        "No payment client available for method: " + event.getProviderType());
            }

            log.info("[PAYMENT-PROCESSOR] Using provider: {} for payment: {}",
                    paymentClient.getProviderName(), event.getPaymentId());

            // Call external payment provider
            PaymentResponse response = paymentClient.processPayment(
                    event.getProviderType(),
                    event.getTotalAmount(),
                    event.getCurrency(),
                    event
            );

            // Handle response
            if (response.isSuccess()) {
                handleSuccessfulPayment(processingLog, response, event);
            } else {
                handleFailedPayment(processingLog, response.getErrorMessage(), event);
            }

        } catch (Exception e) {
            log.error("[PAYMENT-PROCESSOR] Error processing payment: {}",
                    event.getPaymentId(), e);
            handlePaymentException(processingLog, e, event);
            throw e; // Re-throw to trigger circuit breaker
        }
    }

    /**
     * Fallback method when circuit breaker opens
     */
    public void processPaymentFallback(PaymentEvent event, Exception e) {
        log.error("[PAYMENT-PROCESSOR] Circuit breaker activated for payment: {}",
                event.getPaymentId());

        PaymentProcessingLog processingLog = processingLogRepository
                .findByPaymentId(event.getPaymentId())
                .orElse(getOrCreateProcessingLog(event));


        processingLog.setStatus(PaymentStatus.FAILED);
        processingLog.setErrorMessage("Payment service temporarily unavailable: " + e.getMessage());
        processingLog.setRetryCount(processingLog.getRetryCount() + 1);
        processingLog.setLastRetryAt(LocalDateTime.now());
        processingLogRepository.save(processingLog);

        // Notify payment-service
        publishStatusUpdate(processingLog, null, "Circuit breaker open");

        // Publish failure notification
        publishNotification(event.getClientId(), "PAYMENT_FAILED",
                "Payment failed due to service unavailability. Please try again later.",
                event.getPaymentId());

        // Publish audit event
        publishAuditEvent("PAYMENT_FAILED_CIRCUIT_BREAKER",
                String.valueOf(event.getClientId()),
                "Payment failed - circuit breaker open: " + event.getPaymentId());
    }

    /**
     * Get existing payment Processing Log or create new one
     */
    private PaymentProcessingLog getOrCreateProcessingLog(PaymentEvent event) {
        return processingLogRepository.findByPaymentId(event.getPaymentId())
                .orElseGet(() -> PaymentProcessingLog.builder()
                        .paymentId(event.getPaymentId())
                        .clientId(event.getClientId())
                        .totalAmount(event.getTotalAmount())
                        .currency(event.getCurrency())
                        .paymentMethod(event.getPaymentMethod())
                        .status(PaymentStatus.PENDING)
                        .retryCount(0)
                        .providerName(event.getProviderType())
                        .build());
    }

    /**
     * Select payment client based on payment method
     */
    private IPaymentProviderClient selectPaymentClient(PaymentMethod method) {
        return paymentClients.stream()
                .filter(client -> client.supports(method))
                .filter(IPaymentProviderClient::isAvailable)
                .findFirst()
                .orElse(null);
    }

    /**
     * : Select payment client by provider type
     */
    private IPaymentProviderClient selectPaymentClientByProvider(String providerType) {
        return paymentClients.stream()
                .filter(client -> client.supportsProvider(providerType))
                .filter(IPaymentProviderClient::isAvailable)
                .findFirst()
                .orElse(null);
    }

    /**
     * Handle successful payment
     */
    private void handleSuccessfulPayment(PaymentProcessingLog processingLog, PaymentResponse response, PaymentEvent event) {
        log.info("[PAYMENT-PROCESSOR] Payment successful: {}", processingLog.getPaymentId());

        processingLog.setStatus(PaymentStatus.COMPLETED);
        processingLog.setCompletedAt(LocalDateTime.now());
        processingLog.setProviderName(response.getProviderName());
        processingLog.setTransactionId(response.getTransactionId());
        processingLog.setErrorMessage(null);
        processingLogRepository.save(processingLog);

        // Notify payment-service about successful completion
        publishStatusUpdate(processingLog, response, "Payment completed successfully");

        // Publish success notification
        publishNotification(
                event.getClientId(),
                "PAYMENT_SUCCESS",
                String.format("Payment of %.2f %s completed successfully. Transaction ID: %s",
                        event.getTotalAmount(),
                        event.getCurrency(),
                        response.getTransactionId()),
                processingLog.getPaymentId()
        );

        // Publish audit event
        publishAuditEvent(
                "PAYMENT_COMPLETED",
                String.valueOf(event.getClientId()),
                String.format("Payment completed successfully - ID: %d, Amount: %.2f %s, Transaction: %s",
                        processingLog.getPaymentId(),
                        event.getTotalAmount(),
                        event.getCurrency(),
                        response.getTransactionId())
        );

        // Log for ELK
        logProcessingSuccess(processingLog, response);
    }

    /**
     * Handle failed payment
     */
    private void handleFailedPayment(PaymentProcessingLog processingLog, String errorMessage, PaymentEvent event) {
        log.warn("[PAYMENT-PROCESSOR] Payment failed: {} - Reason: {}",
                processingLog.getPaymentId(), errorMessage);

        processingLog.setStatus(PaymentStatus.FAILED);
        processingLog.setErrorMessage(errorMessage);
        processingLog.setRetryCount(processingLog.getRetryCount() + 1);
        processingLog.setLastRetryAt(LocalDateTime.now());
        processingLogRepository.save(processingLog);

        // Notify payment-service about failure
        publishStatusUpdate(processingLog, null, errorMessage);

        // Check if we should retry
        if (processingLog.getRetryCount() < MAX_RETRY_ATTEMPTS) {
            log.info("[PAYMENT-PROCESSOR] Will retry payment: {} (attempt {}/{})",
                    processingLog.getPaymentId(), processingLog.getRetryCount(), MAX_RETRY_ATTEMPTS);
            // Retry will be handled by Kafka reprocessing or scheduled job
        } else {
            log.error("[PAYMENT-PROCESSOR] Max retries reached for payment: {}",
                    processingLog.getPaymentId());
        }

        // Publish failure notification
        publishNotification(
                event.getClientId(),
                "PAYMENT_FAILED",
                String.format("Payment failed: %s. Attempt %d/%d",
                        errorMessage,
                        processingLog.getRetryCount(),
                        MAX_RETRY_ATTEMPTS),
                processingLog.getPaymentId()
        );

        // Publish audit event
        publishAuditEvent(
                "PAYMENT_FAILED",
                String.valueOf(event.getClientId()),
                String.format("Payment failed - ID: %d, Reason: %s, Retry: %d/%d",
                        processingLog.getPaymentId(),
                        errorMessage,
                        processingLog.getRetryCount(),
                        MAX_RETRY_ATTEMPTS)
        );
    }

    /**
     * Handle payment exception
     */
    private void handlePaymentException(PaymentProcessingLog processingLog, Exception e, PaymentEvent event) {
        log.error("[PAYMENT-PROCESSOR] Exception during payment processing: {}",
                processingLog.getPaymentId(), e);

        processingLog.setStatus(PaymentStatus.FAILED);
        processingLog.setErrorMessage("Processing error: " + e.getMessage());
        processingLog.setRetryCount(processingLog.getRetryCount() + 1);
        processingLog.setLastRetryAt(LocalDateTime.now());
        processingLogRepository.save(processingLog);
    }

    /**
     * Publish status update to payment-service
     */
    private void publishStatusUpdate(
            PaymentProcessingLog processingLog,
            PaymentResponse response,
            String additionalInfo) {

        try {
            PaymentStatusUpdateEvent statusEvent = PaymentStatusUpdateEvent.builder()
                    .paymentId(processingLog.getPaymentId())
                    .status(processingLog.getStatus())
                    .transactionId(response != null ? response.getTransactionId() : null)
                    .providerName(response != null ? response.getProviderName() : null)
                    .errorMessage(processingLog.getErrorMessage())
                    .retryCount(processingLog.getRetryCount())
                    .updatedAt(LocalDateTime.now())
                    .build();

            kafkaTemplate.send(
                    PAYMENT_STATUS_TOPIC,
                    String.valueOf(processingLog.getPaymentId()),
                    statusEvent
            );

            log.debug("Published status update for payment {}: {}",
                    processingLog.getPaymentId(), processingLog.getStatus());

        } catch (Exception e) {
            log.error("Failed to publish status update for payment {}",
                    processingLog.getPaymentId(), e);
        }
    }


    /**
     * Publish notification event to Kafka
     */
    private void publishNotification(Long clientId, String type, String message, Long paymentId) {
        try {
            NotificationEvent notification = NotificationEvent.builder()
                    .clientId(clientId)
                    .type(type)
                    .message(message)
                    .relatedEntityId(paymentId)
                    .relatedEntityType("PAYMENT")
                    .timestamp(LocalDateTime.now())
                    .build();

            kafkaTemplate.send(NOTIFICATION_TOPIC, String.valueOf(clientId), notification);
            log.debug("Published notification: {} for client: {}", type, clientId);
        } catch (Exception e) {
            log.error("Failed to publish notification", e);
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
                    .serviceName("payment-processor-worker")
                    .build();

            kafkaTemplate.send(AUDIT_TOPIC, username, audit);
            log.debug("Published audit event: {}", action);
        } catch (Exception e) {
            log.error("Failed to publish audit event", e);
        }
    }

    /**
     * Log payment processing success for ELK
     */
    private void logProcessingSuccess(PaymentProcessingLog processingLog, PaymentResponse response) {
        try {
            Map<String, Object> logData = Map.of(
                    "eventType", "PAYMENT_SUCCESS",
                    "paymentId", processingLog.getId(),
                    "clientId", processingLog.getClientId(),
                    "amount", processingLog.getTotalAmount(),
                    "currency", processingLog.getCurrency(),
                    "paymentMethod", processingLog.getPaymentMethod(),
                    "transactionId", response.getTransactionId(),
                    "provider", response.getProviderName(),
                    "completedAt", processingLog.getCompletedAt()
            );

            log.info("PAYMENT_SUCCESS: {}", objectMapper.writeValueAsString(logData));
        } catch (Exception e) {
            log.warn("Failed to log payment success as JSON", e);
        }
    }
}
