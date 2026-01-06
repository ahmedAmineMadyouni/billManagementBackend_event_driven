package tn.iteam.notificationapiservice.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import tn.iteam.common.model.NotificationType;
import tn.iteam.notificationapiservice.dao.Notification;

import java.util.List;

/**
 * Repository for Notification entity
 */
@Repository
public interface NotificationRepository extends JpaRepository<Notification, Long> {


    /**
     * Find notifications by client with pagination
     */
    Page<Notification> findByClientId(Long clientId, Pageable pageable);

    /**
     * Find unread notifications
     */
    List<Notification> findByClientIdAndIsReadFalse(Long clientId);

    /**
     * Count unread notifications
     */
    Long countByClientIdAndIsReadFalse(Long clientId);

    /**
     * Find notifications by type
     */
    List<Notification> findByClientIdAndNotificationType(Long clientId, NotificationType type);
}
