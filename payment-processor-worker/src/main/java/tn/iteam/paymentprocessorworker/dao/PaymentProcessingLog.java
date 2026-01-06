package tn.iteam.paymentprocessorworker.dao;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import tn.iteam.common.model.PaymentMethod;
import tn.iteam.common.model.PaymentStatus;

import java.time.LocalDateTime;

@Entity
@Table(name = "payment_processing_logs")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PaymentProcessingLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "payment_id", nullable = false)
    private Long paymentId; // Reference to payment-service's payment

    @Column(name = "client_id", nullable = false)
    private Long clientId;

    private Double totalAmount;
    private String currency;

    @Enumerated(EnumType.STRING)
    private PaymentStatus status;

    @Enumerated(EnumType.STRING)
    private PaymentMethod paymentMethod;

    @Column(name = "retry_count")
    private Integer retryCount = 0;

    @Column(name = "last_retry_at")
    private LocalDateTime lastRetryAt;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "provider_name")
    private String providerName;

    @Column(name = "transaction_id")
    private String transactionId;

    @CreationTimestamp
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;
}
