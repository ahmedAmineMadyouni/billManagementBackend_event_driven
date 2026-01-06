package tn.iteam.retryhandlerworker.dao;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

/**
 * Retry Queue Entity
 * Stores failed operations for retry
 */
@Entity
@Table(name = "retry_queue", indexes = {
        @Index(name = "idx_event_type", columnList = "event_type"),
        @Index(name = "idx_status", columnList = "status"),
        @Index(name = "idx_next_retry", columnList = "next_retry_at")
})
@Getter
@Setter
@ToString
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RetryQueueEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_type", nullable = false, length = 50)
    private String eventType; // BILL_SYNC, NOTIFICATION, PAYMENT

    @Column(name = "original_event", columnDefinition = "TEXT", nullable = false)
    private String originalEvent; // JSON of original event

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "retry_count", nullable = false)
    private Integer retryCount;

    @Column(name = "max_retries", nullable = false)
    private Integer maxRetries;

    @Column(name = "status", nullable = false, length = 20)
    private String status; // PENDING, PROCESSING, SUCCESS, FAILED

    @Column(name = "next_retry_at")
    private LocalDateTime nextRetryAt;

    @Column(name = "last_retry_at")
    private LocalDateTime lastRetryAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        if (status == null) {
            status = "PENDING";
        }
        if (retryCount == null) {
            retryCount = 0;
        }
    }
}
