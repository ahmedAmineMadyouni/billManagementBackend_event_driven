package tn.iteam.billsyncworker.dao;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

/**
 * Synchronized Bill Entity
 * Stores bills fetched from external providers
 */
@Entity
@Table(name = "synchronized_bills", indexes = {
        @Index(name = "idx_client_id", columnList = "client_id"),
        @Index(name = "idx_provider", columnList = "provider"),
        @Index(name = "idx_status", columnList = "sync_status"),
        @Index(name = "idx_external_ref", columnList = "external_bill_id")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SynchronizedBill {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "client_id", nullable = false)
    private Long clientId;

    @Column(name = "provider", nullable = false, length = 50)
    private String provider; // WATER, ELECTRICITY, etc.

    @Column(name = "external_bill_id", nullable = false, length = 100)
    private String externalBillId; // ID from external provider

    @Column(name = "account_number", length = 100)
    private String accountNumber;

    @Column(nullable = false)
    private Double amount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "due_date")
    private LocalDateTime dueDate;

    @Column(name = "issue_date")
    private LocalDateTime issueDate;

    @Column(name = "sync_status", nullable = false, length = 20)
    private String syncStatus; // SUCCESS, FAILED, PENDING

    @Column(name = "sync_error_message", columnDefinition = "TEXT")
    private String syncErrorMessage;

    @Column(name = "retry_count", nullable = false)
    private Integer retryCount;

    @Column(name = "last_sync_at")
    private LocalDateTime lastSyncAt;

    @Column(columnDefinition = "JSON")
    private String providerData; // Raw data from provider

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        if (retryCount == null) {
            retryCount = 0;
        }
        if (syncStatus == null) {
            syncStatus = "PENDING";
        }
        if (currency == null) {
            currency = "TND";
        }
    }
}
