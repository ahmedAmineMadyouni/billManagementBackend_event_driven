package tn.iteam.notificationdispatcherworker.client;

import tn.iteam.common.dto.NotificationResult;

/**
 * Interface for notification delivery channels (Email, SMS, Push)
 *  * Implementations: Email, SMS, Push notifications
 */
public interface INotificationChannel {

    /**
     * Send notification to client through this channel
     *
     * @param clientId Client ID
     * @param message Notification message
     * @param type Notification type (PAYMENT_SUCCESS, BILL_DUE, etc.)
     * @return Result with delivery status
     */
    NotificationResult send(Long clientId, String message, String type);

    /**
     * Get channel name (EMAIL, SMS, PUSH)
     */
    String getChannelName();

    /**
     * Check if channel is available/enabled
     */
    boolean isAvailable();
}
