package tn.iteam.common.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.*;
import tn.iteam.common.model.NotificationType;

import java.time.LocalDateTime;

/**
 * DTO for Notification
 */
@Getter
@Setter
@Builder
@ToString
@NoArgsConstructor
@AllArgsConstructor
public class NotificationDTO {

    private Long idNotification;
    private String message;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime dateEnvoi;

    private boolean isRead;
    private NotificationType notificationType;
    private Long clientId;
}
