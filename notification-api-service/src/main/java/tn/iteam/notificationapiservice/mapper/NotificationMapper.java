package tn.iteam.notificationapiservice.mapper;


import org.springframework.stereotype.Component;
import tn.iteam.common.dto.NotificationDTO;
import tn.iteam.notificationapiservice.dao.Notification;

/**
 * Mapper for Notification entity
 */
@Component
public class NotificationMapper {

    public NotificationDTO toDTO(Notification notification) {
        if (notification == null) {
            return null;
        }

        NotificationDTO dto = new NotificationDTO();
        dto.setIdNotification(notification.getIdNotification());
        dto.setMessage(notification.getMessage());
        dto.setDateEnvoi(notification.getDateEnvoi());
        dto.setRead(notification.isRead());
        dto.setNotificationType(notification.getNotificationType());
        dto.setClientId(notification.getClientId());

        return dto;
    }
}
