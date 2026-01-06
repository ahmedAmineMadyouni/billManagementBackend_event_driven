package tn.iteam.service;


import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Timer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.iteam.common.events.PaymentEvent;
import tn.iteam.common.model.PaymentStatus;
import tn.iteam.dao.Payment;
import tn.iteam.dto.PaymentDetailsResponseDTO;
import tn.iteam.dto.PaymentHistoryDTO;
import tn.iteam.dto.PaymentInitiationRequest;
import tn.iteam.dto.PaymentResponseDTO;
import tn.iteam.exceptions.DuplicatePaymentException;
import tn.iteam.exceptions.PaymentNotFoundException;
import tn.iteam.repository.PaymentRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Payment Service
 * Handles payment initiation and publishes events to Kafka
 * corrected : Extracts provider type from bills for proper routing
 */
@Service
@Slf4j
public class PaymentService {

    @Value("${kafka.topics.payment-events:payment-events}")
    private static  String PAYMENT_EVENTS_TOPIC;

    private final PaymentRepository paymentRepository;
    private final KafkaTemplate<String, PaymentEvent> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final Counter paymentSuccessCounter;
    private final Timer paymentProcessingTimer;

    public PaymentService(PaymentRepository paymentRepository, KafkaTemplate<String, PaymentEvent> kafkaTemplate, ObjectMapper objectMapper, Counter paymentSuccessCounter, Timer paymentProcessingTimer) {
        this.paymentRepository = paymentRepository;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.paymentSuccessCounter = paymentSuccessCounter;
        this.paymentProcessingTimer = paymentProcessingTimer;
    }

    /**
     * Initiate a payment
     * Creates payment record and publishes to Kafka
     */
    @Transactional
    public PaymentResponseDTO initiatePayment(
            PaymentInitiationRequest request,
            String idempotencyKey) {

        log.info("[PAYMENT-SERVICE] Initiating payment for client: {}, bills: {}, method: {}",
                request.getClientId(), request.getBillIds(), request.getPaymentMethod());

        // Check for duplicate idempotency key
        if (idempotencyKey != null && !idempotencyKey.isEmpty()) {
            Payment existingPayment = paymentRepository.findByIdempotencyKey(idempotencyKey)
                    .orElse(null);

            if (existingPayment != null) {
                log.warn("[PAYMENT-SERVICE] Duplicate payment request detected: {}", idempotencyKey);
                throw new DuplicatePaymentException(
                        "Payment already initiated with this idempotency key",
                        existingPayment.getId()
                );
            }
        }

        // TODO: Validate bills belong to client and are unpaid
        // This would require calling Bill Aggregator Service
        // For now, we trust the input

        // Calculate total amount (placeholder - should come from bills)
        Double totalAmount = calculateTotalAmount(request.getBillIds());

        // Create payment record
        Payment payment = createPayment(request, totalAmount, idempotencyKey);
        Payment savedPayment = paymentRepository.save(payment);

        log.info("[PAYMENT-SERVICE] Payment created with ID: {}", savedPayment.getId());

        // Publish payment event to Kafka
        publishPaymentEvent(savedPayment, request);

        paymentSuccessCounter.increment();

        // Return response
        return PaymentResponseDTO.builder()
                .paymentId(savedPayment.getId())
                .status(savedPayment.getStatus())
                .message("Payment initiated successfully")
                .createdAt(savedPayment.getCreatedAt())
                .totalAmount(savedPayment.getTotalAmount())
                .currency(savedPayment.getCurrency())
                .paymentMethod(savedPayment.getPaymentMethod())
                .build();
    }

    /**
     * Get payment by ID
     */
    @Transactional(readOnly = true)
    public PaymentDetailsResponseDTO getPaymentById(Long paymentId) {
        log.info("[PAYMENT-SERVICE] Fetching payment: {}", paymentId);

        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new PaymentNotFoundException(
                        "Payment not found with ID: " + paymentId
                ));

        return mapToDetailsResponse(payment);
    }

    /**
     * Get payment history for client
     */
    @Transactional(readOnly = true)
    public PaymentHistoryDTO getPaymentHistory(Long clientId, int page, int size) {
        log.info("[PAYMENT-SERVICE] Fetching payment history for client: {}", clientId);

        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<Payment> paymentPage = paymentRepository.findByClientId(clientId, pageable);

        List<PaymentDetailsResponseDTO> payments = paymentPage.getContent().stream()
                .map(this::mapToDetailsResponse)
                .collect(Collectors.toList());

        return PaymentHistoryDTO.builder()
                .payments(payments)
                .currentPage(paymentPage.getNumber())
                .totalPages(paymentPage.getTotalPages())
                .totalElements(paymentPage.getTotalElements())
                .build();
    }

    /**
     * Create Payment entity from request
     */
    private Payment createPayment(
            PaymentInitiationRequest request,
            Double totalAmount,
            String idempotencyKey) {

        try {
            return Payment.builder()
                    .clientId(request.getClientId())
                    .totalAmount(totalAmount)
                    .currency(request.getCurrency())
                    .status(PaymentStatus.PENDING)
                    .paymentMethod(request.getPaymentMethod())
                    .retryCount(0)
                    .billIds(objectMapper.writeValueAsString(request.getBillIds()))
                    .idempotencyKey(idempotencyKey)
                    .createdAt(LocalDateTime.now())
                    .build();
        } catch (JsonProcessingException e) {
            log.error("[PAYMENT-SERVICE] Error serializing bill IDs", e);
            throw new RuntimeException("Failed to create payment", e);
        }
    }

    /**
     * Publish PaymentEvent to Kafka
     * CRITICAL: Must match exact schema expected by Payment Processor Worker
     */
    private void publishPaymentEvent(Payment payment, PaymentInitiationRequest request) {
        try {
            // Convert DTO to Event PaymentDetails
            PaymentEvent.PaymentDetails eventDetails = PaymentEvent.PaymentDetails.builder()
                    .cardNumber(request.getPaymentDetails().getCardNumber())
                    .cardHolderName(request.getPaymentDetails().getCardHolderName())
                    .expiryDate(request.getPaymentDetails().getExpiryDate())
                    .cvv(request.getPaymentDetails().getCvv())
                    .phoneNumber(request.getPaymentDetails().getPhoneNumber())
                    .provider(request.getPaymentDetails().getProvider())
                    .iban(request.getPaymentDetails().getIban())
                    .bankName(request.getPaymentDetails().getBankName())
                    .walletId(request.getPaymentDetails().getWalletId())
                    .walletProvider(request.getPaymentDetails().getWalletProvider())
                    .build();

            // Create PaymentEvent with EXACT schema
            PaymentEvent event = PaymentEvent.builder()
                    .paymentId(payment.getId())
                    .clientId(payment.getClientId())
                    .billIds(request.getBillIds())
                    .totalAmount(payment.getTotalAmount())
                    .currency(payment.getCurrency())
                    .providerType(request.getProviderType())
                    .paymentMethod(payment.getPaymentMethod())
                    .paymentDetails(eventDetails)
                    .timestamp(LocalDateTime.now())
                    .eventType("PAYMENT_INITIATED")
                    .build();

            // Publish to Kafka
            kafkaTemplate.send(PAYMENT_EVENTS_TOPIC, String.valueOf(payment.getClientId()), event)
                    .whenComplete((result, ex) -> {
                        if (ex != null) {
                            log.error("[PAYMENT-SERVICE] Failed to publish payment event: {}",
                                    payment.getId(), ex);
                        } else {
                            log.info("[PAYMENT-SERVICE] Payment event published successfully: {} to partition: {}",
                                    payment.getId(), result.getRecordMetadata().partition());
                        }
                    });

            // Log structured event for ELK
            logPaymentEvent(payment, event);

        } catch (Exception e) {
            log.error("[PAYMENT-SERVICE] Error publishing payment event: {}", payment.getId(), e);
            throw new RuntimeException("Failed to publish payment event", e);
        }
    }

    /**
     * Calculate total amount from bills
     * TODO: Call Bill Aggregator Service to get actual amounts
     */
    private Double calculateTotalAmount(List<Long> billIds) {
        // Placeholder: In production, fetch bills and sum amounts
        // For now, return mock amount
        return billIds.size() * 50.0; // Mock: 50 TND per bill
    }

    /**
     * Map Payment entity to response DTO
     */
    private PaymentDetailsResponseDTO mapToDetailsResponse(Payment payment) {
        try {
            List<Long> billIds = objectMapper.readValue(
                    payment.getBillIds(),
                    objectMapper.getTypeFactory().constructCollectionType(List.class, Long.class)
            );

            return PaymentDetailsResponseDTO.builder()
                    .paymentId(payment.getId())
                    .clientId(payment.getClientId())
                    .totalAmount(payment.getTotalAmount())
                    .currency(payment.getCurrency())
                    .status(payment.getStatus())
                    .paymentMethod(payment.getPaymentMethod())
                    .billIds(billIds)
                    .retryCount(payment.getRetryCount())
                    .errorMessage(payment.getErrorMessage())
                    .createdAt(payment.getCreatedAt())
                    .updatedAt(payment.getUpdatedAt())
                    .completedAt(payment.getCompletedAt())
                    .build();
        } catch (Exception e) {
            log.error("[PAYMENT-SERVICE] Error parsing bill IDs", e);
            throw new RuntimeException("Failed to parse payment details", e);
        }
    }

    /**
     * Log payment event for ELK
     */
    private void logPaymentEvent(Payment payment, PaymentEvent event) {
        try {
            log.info("[PAYMENT-EVENT-PUBLISHED] {}",
                    objectMapper.writeValueAsString(java.util.Map.of(
                            "eventType", "PAYMENT_INITIATED",
                            "paymentId", payment.getId(),
                            "clientId", payment.getClientId(),
                            "amount", payment.getTotalAmount(),
                            "currency", payment.getCurrency(),
                            "paymentMethod", payment.getPaymentMethod(),
                            "billCount", event.getBillIds().size(),
                            "timestamp", event.getTimestamp()
                    )));
        } catch (Exception e) {
            log.warn("[PAYMENT-SERVICE] Failed to log payment event as JSON", e);
        }
    }
}
