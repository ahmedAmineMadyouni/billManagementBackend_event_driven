package tn.iteam.notificationapiservice.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.iteam.common.events.NotificationCreatedEvent;
import tn.iteam.common.model.NotificationType;
import tn.iteam.notificationapiservice.dao.Notification;
import tn.iteam.notificationapiservice.repository.NotificationRepository;

import java.time.LocalDateTime;

/**
 * Service for syncing notifications from Dispatcher Worker
 * Maintains the API Service's view of notification history
 */
@Service
@Slf4j
public class NotificationSyncService {

    private final NotificationRepository notificationRepository;

    public NotificationSyncService(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    /**
     * Sync notification from dispatcher to API database
     */
    @Transactional
    public void syncNotificationFromDispatcher(NotificationCreatedEvent event) {
        log.info("[NOTIFICATION-SYNC] Syncing notification for client: {} - Type: {}",
                event.getClientId(), event.getNotificationType());

        try {
            // Create notification in API database
            Notification notification = new Notification();
            notification.setClientId(event.getClientId());
            notification.setMessage(event.getMessage());
            notification.setDateEnvoi(event.getSentAt() != null ? event.getSentAt() : LocalDateTime.now());
            notification.setRead(false);
            notification.setNotificationType(mapToNotificationType(event.getNotificationType()));

            notificationRepository.save(notification);

            log.debug("[NOTIFICATION-SYNC] Notification saved - ID: {}, Client: {}",
                    notification.getIdNotification(), event.getClientId());

        } catch (Exception e) {
            log.error("[NOTIFICATION-SYNC] Error syncing notification for client: {}",
                    event.getClientId(), e);
            throw new RuntimeException("Failed to sync notification", e);
        }
    }

    /**
     * Map event type to NotificationType enum
     */
    private NotificationType mapToNotificationType(String eventType) {
        if (eventType == null) {
            return NotificationType.BILL_IN_PROGRESS;
        }

        return switch (eventType.toUpperCase()) {
            case "PAYMENT_SUCCESS" -> NotificationType.BILL_PAYED;
            case "PAYMENT_FAILED" -> NotificationType.BILL_FAILED;
            case "BILL_DUE" -> NotificationType.BILL_IN_PROGRESS;
            case "BILL_OVERDUE" -> NotificationType.BILL_OVERDUE;
            case "BILL_CANCELLED" -> NotificationType.BILL_CANCELLED;
            case "ACCOUNT_UNLOCKED" -> NotificationType.ACCOUNT_UNLOCKED;
            case "PASSWORD_CHANGED" -> NotificationType.PASSWORD_CHANGED;
            case "CLIENT_CREATED" -> NotificationType.CLIENT_CREATED;
            case "CLIENT_UPDATED" -> NotificationType.CLIENT_UPDATED;
            case "SECURITY_ALERT" -> NotificationType.SECURITY_ALERT;
            default -> {
                log.warn("[NOTIFICATION-SYNC] Unknown notification type: {}, using default",
                        eventType);
                yield NotificationType.BILL_IN_PROGRESS;
            }
        };
    }
}
