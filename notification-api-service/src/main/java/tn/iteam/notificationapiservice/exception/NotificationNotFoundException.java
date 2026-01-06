package tn.iteam.notificationapiservice.exception;

/**
 * Exception thrown when notification is not found
 */
public class NotificationNotFoundException extends RuntimeException {

    public NotificationNotFoundException(String message) {
        super(message);
    }
}
