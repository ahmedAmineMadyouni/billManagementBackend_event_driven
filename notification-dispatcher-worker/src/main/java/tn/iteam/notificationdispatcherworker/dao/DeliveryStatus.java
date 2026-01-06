package tn.iteam.notificationdispatcherworker.dao;

public enum DeliveryStatus {
    PENDING,   // Queued for delivery
    SENT,      // Successfully sent to provider
    DELIVERED, // Provider confirmed delivery (if supported)
    FAILED,    // Delivery failed
    RETRY      // Scheduled for retry
}