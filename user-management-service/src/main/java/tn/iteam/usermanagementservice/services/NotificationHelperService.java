package tn.iteam.usermanagementservice.services;

import tn.iteam.usermanagementservice.dao.Client;

/**
 * Service interface for publishing notification events
 */
public interface NotificationHelperService {
    /**
     * Publish CLIENT_CREATED notification event
     */
    void createClientCreatedNotification(Client client);
    /**
     * Publish PASSWORD_CHANGED notification event
     */
    void createPasswordUpdatedNotification(Client user);
    /**
     * Publish ACCOUNT_UNLOCKED notification event
     */
    void createClientAccountUnlockedNotification(Client user);
    /**
     * Publish CLIENT_UPDATED notification event
     */
    void createClientUpdatedNotification(Client newClient, Client oldClient);

    /**
     * Publish ACCOUNT_LOCKED notification event
     */
    void createAccountLockedNotification(Client client);

    /**
     * Publish FAILED_LOGIN notification event
     */
    void createFailedLoginNotification(Client client, int attemptNumber);
}
