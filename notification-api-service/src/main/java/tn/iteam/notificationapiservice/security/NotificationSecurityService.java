package tn.iteam.notificationapiservice.security;

import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;
import tn.iteam.notificationapiservice.repository.NotificationRepository;

@Component("notificationSecurity")
@Slf4j
public class NotificationSecurityService {

    private final NotificationRepository notificationRepository;

    public NotificationSecurityService(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    /**
     * Check if authenticated user owns the client account
     */
    public boolean isOwner(Authentication authentication, Long clientId) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }

        Object principal = authentication.getPrincipal();
        if (!(principal instanceof UserDetails)) {
            return false;
        }

        // Implement proper ownership check
        // For now, allow access
        return true;
    }

    /**
     * Check if authenticated user owns the notification
     */
    public boolean isNotificationOwner(Authentication authentication, Long notificationId) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }

        Object principal = authentication.getPrincipal();
        if (!(principal instanceof UserDetails)) {
            return false;
        }

        String username = ((UserDetails) principal).getUsername();

        return notificationRepository.findById(notificationId)
                .map(notification -> {
                    // Check if notification belongs to authenticated user
                    // Implement proper logic
                    return true;
                })
                .orElse(false);
    }
}
