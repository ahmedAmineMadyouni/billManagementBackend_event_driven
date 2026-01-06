package tn.iteam.notificationdispatcherworker.dao;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Notification dispatch entity for Dispatcher Worker
 * Tracks actual notification delivery to external providers
 */
@Entity
@Table(name = "notification_dispatch",
        indexes = {
                @Index(name = "idx_client_status", columnList = "clientId,status"),
                @Index(name = "idx_created_at", columnList = "createdAt"),
                @Index(name = "idx_channel_status", columnList = "channel,status")
        })
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class NotificationDispatch {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long clientId;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String message;

    @Column(nullable = false, length = 50)
    private String type; // PAYMENT_SUCCESS, PAYMENT_FAILED, etc.

    @Column(nullable = false, length = 20)
    private String channel; // EMAIL, SMS, PUSH

    // Provider details
    @Column(length = 50)
    private String providerName; // SendGrid, Twilio, Firebase

    @Column(length = 255)
    private String providerMessageId; // External provider's message ID

    // Delivery tracking
    @Column(nullable = false, length = 20)
    @Enumerated(EnumType.STRING)
    private DeliveryStatus status = DeliveryStatus.PENDING;

    @Column
    private LocalDateTime sentAt;

    @Column(columnDefinition = "TEXT")
    private String errorMessage;

    @Column(nullable = false)
    private Integer retryCount = 0;

    // Metadata
    @Column
    private Long relatedEntityId;

    @Column(length = 50)
    private String relatedEntityType; // PAYMENT, BILL

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column
    private LocalDateTime updatedAt;

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

}
