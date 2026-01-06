package tn.iteam.common.events;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Event published when Dispatcher Worker creates a notification
 * Consumed by Notification API Service to sync notification data
 *
 * This enables database-per-service pattern:
 * - Dispatcher DB: Tracks delivery status, provider details
 * - API DB: User-facing notification history
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@ToString
public class NotificationCreatedEvent {

    /**
     * ID from dispatcher's database (for reference only)
     */
    private Long dispatchId;

    /**
     * Client who receives the notification
     */
    private Long clientId;

    /**
     * Notification message content
     */
    private String message;

    /**
     * Notification type (PAYMENT_SUCCESS, BILL_DUE, etc.)
     */
    private String notificationType;

    /**
     * Delivery channel used (EMAIL, SMS, PUSH)
     */
    private String channel;

    /**
     * Was the notification successfully sent?
     */
    private Boolean sent;

    /**
     * External provider's message ID (for tracking)
     */
    private String providerMessageId;

    /**
     * Related entity ID (payment ID, bill ID, etc.)
     */
    private Long relatedEntityId;

    /**
     * Related entity type (PAYMENT, BILL, etc.)
     */
    private String relatedEntityType;

    /**
     * When the notification was sent
     */
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime sentAt;

    /**
     * Event timestamp
     */
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime timestamp;
}
