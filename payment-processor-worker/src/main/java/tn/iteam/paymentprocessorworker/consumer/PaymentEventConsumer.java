package tn.iteam.paymentprocessorworker.consumer;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;
import tn.iteam.common.events.PaymentEvent;
import tn.iteam.paymentprocessorworker.service.PaymentProcessorService;

import java.util.Map;

/**
 * Kafka consumer for payment events
 * Listens to 'payment-events' topic
 */
@Component
@Slf4j
public class PaymentEventConsumer {

    private final PaymentProcessorService paymentProcessorService;
    private final ObjectMapper objectMapper;

    public PaymentEventConsumer(PaymentProcessorService paymentProcessorService, ObjectMapper objectMapper) {
        this.paymentProcessorService = paymentProcessorService;
        this.objectMapper = objectMapper;
    }

    /**
     * Consume payment events from Kafka
     * Uses manual acknowledgment for reliability
     */
    @KafkaListener(
            topics = "${kafka.topics.payment-events:payment-events}",
            groupId = "${spring.kafka.consumer.group-id}",
            containerFactory = "kafkaListenerContainerFactory"
    )
    public void consumePaymentEvent(
            @Payload PaymentEvent event,
            @Header(KafkaHeaders.RECEIVED_KEY) String key,
            @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
            @Header(KafkaHeaders.OFFSET) long offset,
            Acknowledgment acknowledgment) {

        log.info("=== Payment Event Received ===");
        log.info("Key: {}, Partition: {}, Offset: {}", key, partition, offset);
        log.info("Payment ID: {}, Client: {}, Amount: {} {}, Provider type: {}",
                event.getPaymentId(),
                event.getClientId(),
                event.getTotalAmount(),
                event.getCurrency(),
                event.getProviderType());
        log.info("Payment Method: {}, Event Type: {}",
                event.getPaymentMethod(),
                event.getEventType());

        try {
            // Log event as JSON for ELK
            logEventForELK(event, partition, offset);

            // Process payment
            paymentProcessorService.processPayment(event);

            // Acknowledge message after successful processing
            acknowledgment.acknowledge();

            log.info("Payment event processed successfully - Payment ID: {}",
                    event.getPaymentId());

        } catch (Exception e) {
            log.error("Error processing payment event - Payment ID: {}",
                    event.getPaymentId(), e);

            // Don't acknowledge - message will be reprocessed
            // In production, implement DLQ (Dead Letter Queue) after max retries
            throw new RuntimeException("Payment processing failed", e);
        }
    }

    /**
     * Log event in JSON format for ELK
     */
    private void logEventForELK(PaymentEvent event, int partition, long offset) {
        try {
            log.info("PAYMENT_EVENT_CONSUMED: {}",
                    objectMapper.writeValueAsString(Map.of(
                            "eventType", "PAYMENT_EVENT_CONSUMED",
                            "paymentId", event.getPaymentId(),
                            "clientId", event.getClientId(),
                            "amount", event.getTotalAmount(),
                            "currency", event.getCurrency(),
                            "paymentMethod", event.getPaymentMethod(),
                            "billCount", event.getBillIds().size(),
                            "kafkaPartition", partition,
                            "kafkaOffset", offset,
                            "timestamp", event.getTimestamp()
                    )));
        } catch (Exception e) {
            log.warn("Failed to log event as JSON", e);
        }
    }
}
