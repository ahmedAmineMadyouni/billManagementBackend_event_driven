package tn.iteam.common.events;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Notification event published to Kafka
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@ToString
public class NotificationEvent {

    private Long clientId;
    private String type; // PAYMENT_SUCCESS, PAYMENT_FAILED, BILL_DUE, etc.
    private String message;
    private String channel; // EMAIL, SMS, PUSH
    private Long relatedEntityId;
    private String relatedEntityType; // PAYMENT, BILL, etc.

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime timestamp;
}
