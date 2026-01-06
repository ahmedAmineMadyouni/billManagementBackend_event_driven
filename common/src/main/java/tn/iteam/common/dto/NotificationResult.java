package tn.iteam.common.dto;

import lombok.*;

/**
 * Result of notification dispatch
 */
/**
 * Result of notification delivery attempt
 * Returned by notification channel implementations
 */
@Getter
@Setter
@ToString
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationResult {

    /**
     * Was the notification sent successfully?
     */
    private boolean success;
    /**
     * Channel used (EMAIL, SMS, PUSH)
     */
    private String channel;
    /**
     * Provider name (SendGrid, Twilio, Firebase, etc.)
     */
    private String providerName;
    /**
     * Provider's message ID for tracking
     */
    private String messageId;
    /**
     * Error message if failed
     */
    private String errorMessage;
    private String errorCode;
    /**
     * Can this failure be retried?
     */
    private boolean retriable;
    /**
     * HTTP status code from provider (optional)
     */
    private Integer httpStatus;

    /**
     * Response time in milliseconds (optional)
     */
    private Long responseTimeMs;

}
