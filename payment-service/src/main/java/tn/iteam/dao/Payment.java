package tn.iteam.dao;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import tn.iteam.common.model.PaymentMethod;
import tn.iteam.common.model.PaymentStatus;

import java.time.LocalDateTime;

/**
 * Payment Entity
 * Stores initial payment state before processing
 */
@Entity
@Table(name = "payments", indexes = {
        @Index(name = "idx_client_id", columnList = "client_id"),
        @Index(name = "idx_status", columnList = "status"),
        @Index(name = "idx_created_at", columnList = "created_at")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "client_id", nullable = false)
    private Long clientId;

    @Column(nullable = false)
    private Double totalAmount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", nullable = false, length = 20)
    private PaymentMethod paymentMethod;

    @Column(name = "retry_count", nullable = false)
    private Integer retryCount;

    @Column(name = "last-retry-at",nullable = true,updatable = true)
    private LocalDateTime lastRetryAt;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "bill_ids", columnDefinition = "JSON", nullable = false)
    private String billIds; // Stored as JSON array

    @Column(name = "idempotency_key", unique = true, length = 100)
    private String idempotencyKey;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    //    @ManyToOne(fetch = FetchType.LAZY)
//    @JoinColumn(name = "id_user")
//    private Client client;
    // will have a transient field (model)

    @PrePersist
    protected void onCreate() {
        if (status == null) {
            status = PaymentStatus.PENDING;
        }
        if (retryCount == null) {
            retryCount = 0;
        }
        if (currency == null) {
            currency = "TND";
        }
    }
}
