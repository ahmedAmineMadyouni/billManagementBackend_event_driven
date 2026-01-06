package tn.iteam.notificationapiservice.service.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.iteam.common.dto.NotificationDTO;
import tn.iteam.common.model.NotificationType;
import tn.iteam.notificationapiservice.dao.Notification;
import tn.iteam.notificationapiservice.exception.NotificationNotFoundException;
import tn.iteam.notificationapiservice.mapper.NotificationMapper;
import tn.iteam.notificationapiservice.repository.NotificationRepository;
import tn.iteam.notificationapiservice.service.NotificationService;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Service for managing notifications
 */
@Service
@Slf4j
@Transactional
public class NotificationServiceImpl implements NotificationService {

    private final NotificationRepository notificationRepository;
    private final NotificationMapper notificationMapper;

    public NotificationServiceImpl(NotificationRepository notificationRepository, NotificationMapper notificationMapper) {
        this.notificationRepository = notificationRepository;
        this.notificationMapper = notificationMapper;
    }


    /**
     * Get notifications by client with pagination
     */
    @Override
    @Transactional(readOnly = true)
    public Page<NotificationDTO> getNotificationsByClient(Long clientId, Pageable pageable) {
        log.info("Fetching notifications for client: {}", clientId);

        Page<Notification> notifications = notificationRepository.findByClientId(clientId, pageable);

        return notifications.map(notificationMapper::toDTO);
    }

    /**
     * Get unread notification count
     */
    @Override
    @Transactional(readOnly = true)
    public Long getUnreadCount(Long clientId) {
        log.info("Getting unread count for client: {}", clientId);

        return notificationRepository.countByClientIdAndIsReadFalse(clientId);
    }

    /**
     * Get unread notifications
     */
    @Override
    @Transactional(readOnly = true)
    public List<NotificationDTO> getUnreadNotifications(Long clientId) {
        log.info("Fetching unread notifications for client: {}", clientId);

        List<Notification> notifications = notificationRepository.findByClientIdAndIsReadFalse(clientId);

        return notifications.stream()
                .map(notificationMapper::toDTO)
                .collect(Collectors.toList());
    }

    /**
     * Mark notification as read
     */
    @Override
    public NotificationDTO markAsRead(Long notificationId) {
        log.info("Marking notification as read: {}", notificationId);

        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new NotificationNotFoundException(
                        "Notification not found with ID: " + notificationId));

        notification.setRead(true);
        Notification updated = notificationRepository.save(notification);

        return notificationMapper.toDTO(updated);
    }


    /**
     * Mark all notifications as read
     */
    @Override
    public int markAllAsRead(Long clientId) {
        log.info("Marking all notifications as read for client: {}", clientId);

        List<Notification> unreadNotifications =
                notificationRepository.findByClientIdAndIsReadFalse(clientId);

        unreadNotifications.forEach(n -> n.setRead(true));
        notificationRepository.saveAll(unreadNotifications);

        return unreadNotifications.size();
    }

    /**
     * Get notification by ID
     */
    @Override
    public NotificationDTO getNotificationById(Long notificationId) {
        log.info("Fetching notification: {}", notificationId);

        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new NotificationNotFoundException(
                        "Notification not found with ID: " + notificationId));

        return notificationMapper.toDTO(notification);
    }

    /**
     * Delete notification
     */
    @Override
    public void deleteNotification(Long notificationId) {
        log.info("Deleting notification: {}", notificationId);

        if (!notificationRepository.existsById(notificationId)) {
            throw new NotificationNotFoundException(
                    "Notification not found with ID: " + notificationId);
        }

        notificationRepository.deleteById(notificationId);
    }

    /**
     * Get notifications by type
     */
    @Override
    @Transactional(readOnly = true)
    public List<NotificationDTO> getNotificationsByType(Long clientId, String type) {
        log.info("Fetching {} notifications for client: {}", type, clientId);

        NotificationType notificationType = NotificationType.valueOf(type.toUpperCase());

        List<Notification> notifications =
                notificationRepository.findByClientIdAndNotificationType(clientId, notificationType);

        return notifications.stream()
                .map(notificationMapper::toDTO)
                .collect(Collectors.toList());
    }
}
