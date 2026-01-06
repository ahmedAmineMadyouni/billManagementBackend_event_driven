package tn.iteam.usermanagementservice.services.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.iteam.common.events.NotificationEvent;
import tn.iteam.usermanagementservice.dao.Client;
import tn.iteam.common.model.NotificationType;
import tn.iteam.usermanagementservice.services.NotificationHelperService;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Helper service for publishing notification events
 * Publishes to Kafka instead of direct database writes
 *
 * Event Flow:
 * User Service → Kafka: notification-events
 * → Notification Dispatcher Worker → External Providers
 * → Kafka: notification-created-events
 * → Notification API Service → User sees notification
 */
@Service
@Slf4j
public class NotificationHelperServiceImpl implements NotificationHelperService {

    private static final String NOTIFICATION_TOPIC = "notification-events";

    @Value("${kafka.topics.notification-events:notification-events}")
    private String notificationTopic;

    private final KafkaTemplate<String, Object> kafkaTemplate;

    public NotificationHelperServiceImpl(KafkaTemplate<String, Object> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    @Override
    @Transactional
    public void createClientCreatedNotification(Client client) {
        log.info("[NOTIFICATION] Publishing CLIENT_CREATED notification for client: {}",
                client.getIdUtilisateur());

        NotificationEvent event = NotificationEvent.builder()
                .clientId(client.getIdUtilisateur())
                .type("CLIENT_CREATED")
                .message(String.format(
                        "Welcome %s %s! Your account has been successfully created. " +
                                "You can now manage your bills and payments.",
                        client.getPrenom(), client.getNom()))
                .channel("EMAIL") // Default to email
                .relatedEntityId(client.getIdUtilisateur())
                .relatedEntityType("CLIENT")
                .timestamp(LocalDateTime.now())
                .build();

        publishNotificationEvent(event);
    }

    @Override
    public void createPasswordUpdatedNotification(Client client) {

        log.info("[NOTIFICATION] Publishing PASSWORD_CHANGED notification for client: {}",
                client.getIdUtilisateur());

        NotificationEvent event = NotificationEvent.builder()
                .clientId(client.getIdUtilisateur())
                .type("PASSWORD_CHANGED")
                .message(String.format(
                        "Hello %s, your password has been successfully updated. " +
                                "If you did not make this change, please contact support immediately.",
                        client.getPrenom()))
                .channel("EMAIL")
                .relatedEntityId(client.getIdUtilisateur())
                .relatedEntityType("CLIENT")
                .timestamp(LocalDateTime.now())
                .build();

        publishNotificationEvent(event);

    }

    @Override
    public void createClientAccountUnlockedNotification(Client client) {

        log.info("[NOTIFICATION] Publishing ACCOUNT_UNLOCKED notification for client: {}",
                client.getIdUtilisateur());

        NotificationEvent event = NotificationEvent.builder()
                .clientId(client.getIdUtilisateur())
                .type("ACCOUNT_UNLOCKED")
                .message(String.format(
                        "Good news %s! Your account has been unlocked by an administrator. " +
                                "You can now log in to access your account.",
                        client.getPrenom()))
                .channel("EMAIL")
                .relatedEntityId(client.getIdUtilisateur())
                .relatedEntityType("CLIENT")
                .timestamp(LocalDateTime.now())
                .build();

        publishNotificationEvent(event);



    }

    @Override
    public void createClientUpdatedNotification(Client newClient, Client oldClient) {
        log.info("[NOTIFICATION] Publishing CLIENT_UPDATED notification for client: {}",
                newClient.getIdUtilisateur());

        if (!Objects.equals(oldClient.getIdUtilisateur(), newClient.getIdUtilisateur())) {
            throw new IllegalArgumentException("Client IDs do not match");
        }
        // Build detailed change message
        StringBuilder changes = new StringBuilder();

        if (!oldClient.getPrenom().equals(newClient.getPrenom())) {
            changes.append(String.format("First name: %s → %s. ",
                    oldClient.getPrenom(), newClient.getPrenom()));
        }

        if (!oldClient.getNom().equals(newClient.getNom())) {
            changes.append(String.format("Last name: %s → %s. ",
                    oldClient.getNom(), newClient.getNom()));
        }

        if (!oldClient.getUsername().equals(newClient.getUsername())) {
            changes.append(String.format("Username: %s → %s. ",
                    oldClient.getUsername(), newClient.getUsername()));
        }

        if (!oldClient.getEmail().equals(newClient.getEmail())) {
            changes.append(String.format("Email: %s → %s. ",
                    oldClient.getEmail(), newClient.getEmail()));
        }

        if (!oldClient.getPhone().equals(newClient.getPhone())) {
            changes.append(String.format("Phone: %s → %s. ",
                    oldClient.getPhone(), newClient.getPhone()));
        }

        String message = changes.length() > 0
                ? String.format("Your profile has been updated. Changes: %s", changes.toString())
                : "Your profile has been updated.";

        NotificationEvent event = NotificationEvent.builder()
                .clientId(newClient.getIdUtilisateur())
                .type("CLIENT_UPDATED")
                .message(message)
                .channel("EMAIL")
                .relatedEntityId(newClient.getIdUtilisateur())
                .relatedEntityType("CLIENT")
                .timestamp(LocalDateTime.now())
                .build();

        publishNotificationEvent(event);

    }

    /**
     * Notification for account locked
     */
    public void createAccountLockedNotification(Client client) {
        log.info("[NOTIFICATION] Publishing ACCOUNT_LOCKED notification for client: {}",
                client.getIdUtilisateur());

        NotificationEvent event = NotificationEvent.builder()
                .clientId(client.getIdUtilisateur())
                .type("SECURITY_ALERT")
                .message(String.format(
                        "Security Alert: Your account has been locked due to multiple failed login attempts. " +
                                "Please contact support to unlock your account."))
                .channel("EMAIL")
                .relatedEntityId(client.getIdUtilisateur())
                .relatedEntityType("CLIENT")
                .timestamp(LocalDateTime.now())
                .build();

        publishNotificationEvent(event);
    }

    /**
     * Notification for failed login attempt
     */
    public void createFailedLoginNotification(Client client, int attemptNumber) {
        log.info("[NOTIFICATION] Publishing FAILED_LOGIN notification for client: {}",
                client.getIdUtilisateur());

        NotificationEvent event = NotificationEvent.builder()
                .clientId(client.getIdUtilisateur())
                .type("SECURITY_ALERT")
                .message(String.format(
                        "Security Alert: Failed login attempt #%d detected on your account. " +
                                "If this wasn't you, please secure your account immediately.",
                        attemptNumber))
                .channel("EMAIL")
                .relatedEntityId(client.getIdUtilisateur())
                .relatedEntityType("CLIENT")
                .timestamp(LocalDateTime.now())
                .build();

        publishNotificationEvent(event);
    }

    /**
     * Publish notification event to Kafka
     */
    private void publishNotificationEvent(NotificationEvent event) {
        try {
            kafkaTemplate.send(notificationTopic, String.valueOf(event.getClientId()), event)
                    .whenComplete((result, ex) -> {
                        if (ex != null) {
                            log.error("[NOTIFICATION] Failed to publish notification event for client: {}",
                                    event.getClientId(), ex);
                        } else {
                            log.debug("[NOTIFICATION] Notification event published successfully - " +
                                            "Client: {}, Type: {}",
                                    event.getClientId(), event.getType());
                        }
                    });
        } catch (Exception e) {
            log.error("[NOTIFICATION] Error publishing notification event", e);
        }
    }
}
