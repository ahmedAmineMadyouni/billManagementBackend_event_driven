package tn.iteam.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.iteam.common.events.PaymentStatusUpdateEvent;
import tn.iteam.dao.Payment;
import tn.iteam.repository.PaymentRepository;

@Service
@Slf4j
public class PaymentStatusUpdateConsumer {

    private final PaymentRepository paymentRepository;

    public PaymentStatusUpdateConsumer(PaymentRepository paymentRepository) {
        this.paymentRepository = paymentRepository;
    }

    @KafkaListener(
            topics = "${kafka.topics.payment-status-updates:payment-status-updates}",
            groupId = "${spring.application.name}-status-group"
    )
    @Transactional
    public void updatePaymentStatus(PaymentStatusUpdateEvent event) {
        log.info("[PAYMENT-SERVICE] Received status update for payment {}: {}",
                event.getPaymentId(), event.getStatus());

        Payment payment = paymentRepository.findById(event.getPaymentId())
                .orElseThrow(() -> {
                    log.error("[PAYMENT-SERVICE] Payment not found for status update: {}",
                            event.getPaymentId());
                    return new RuntimeException("Payment not found: " + event.getPaymentId());
                });

        // Update payment with info from processor
        payment.setStatus(event.getStatus());
        payment.setErrorMessage(event.getErrorMessage());
        payment.setCompletedAt(event.getUpdatedAt());

        // You could also store transactionId if needed
        // payment.setTransactionId(event.getTransactionId());

        paymentRepository.save(payment);

        log.info("[PAYMENT-SERVICE] Updated payment {} status to {}",
                payment.getId(), payment.getStatus());
    }
}
