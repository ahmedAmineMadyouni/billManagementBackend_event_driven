package tn.iteam.notificationapiservice.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import tn.iteam.common.dto.NotificationDTO;
import tn.iteam.common.model.NotificationType;
import tn.iteam.notificationapiservice.dao.Notification;

import java.util.List;

public interface NotificationService {

    Page<NotificationDTO> getNotificationsByClient(Long clientId, Pageable pageable);

    Long getUnreadCount(Long clientId);

    List<NotificationDTO> getUnreadNotifications(Long clientId);

    NotificationDTO markAsRead(Long notificationId);

    int markAllAsRead(Long clientId);

    NotificationDTO getNotificationById(Long notificationId);

    void deleteNotification(Long notificationId);

    List<NotificationDTO> getNotificationsByType(Long clientId, String type);

}
