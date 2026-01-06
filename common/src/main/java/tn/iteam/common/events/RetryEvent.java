package tn.iteam.common.events;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Retry event for failed operations
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@ToString
public class RetryEvent {

    private String eventType; // NOTIFICATION, PAYMENT, etc.
    private String originalEvent; // JSON of original event
    private String errorMessage;
    private Integer retryCount;
    private Integer maxRetries;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime timestamp;
}
