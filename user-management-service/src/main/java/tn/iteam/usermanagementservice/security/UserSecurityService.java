package tn.iteam.usermanagementservice.security;

import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;
import tn.iteam.usermanagementservice.repositories.UserRepository;

/**
 * Security service to check user ownership and permissions
 */
@Component("userSecurity")
@Slf4j
public class UserSecurityService {

    private final UserRepository userRepository;

    public UserSecurityService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    /**
     * Check if the authenticated user is the owner of the resource
     */
    public boolean isOwner(Authentication authentication, Long userId) {

        if (authentication == null || !authentication.isAuthenticated()) {
            log.debug("Authentication is null or not authenticated");
            return false;
        }

        Object principal = authentication.getPrincipal();

        if (!(principal instanceof UserDetails)) {
            log.debug("Principal is not an instance of UserDetails");
            return false;
        }

        String username = ((UserDetails) principal).getUsername();
        log.debug("Checking ownership for user: {} against userId: {}", username, userId);

        return userRepository.findById(userId)
                .map(user -> {
                    // Check if username or email matches
                    boolean isOwner = user.getUsername().equals(username) || user.getEmail().equals(username);
                    log.debug("User {} is owner of resource {}: {}", username, userId, isOwner);
                    return isOwner;
                }).orElse(false);
    }

    /**
     * Check if the authenticated user is the owner by username
     */
    public boolean isOwnerByUsername(Authentication authentication, String username) {
        if (authentication == null || !authentication.isAuthenticated()) {
            log.debug("Authentication is null or not authenticated");
            return false;
        }

        Object principal = authentication.getPrincipal();
        if (!(principal instanceof UserDetails)) {
            log.debug("Principal is not an instance of UserDetails");
            return false;
        }

        String authenticatedUsername = ((UserDetails) principal).getUsername();
        boolean isOwner = authenticatedUsername.equals(username);

        log.debug("User {} checking ownership of username {}: {}",
                authenticatedUsername, username, isOwner);

        return isOwner;
    }

    /**
     * Check if the authenticated user is the owner by email
     */
    public boolean isOwnerByEmail(Authentication authentication, String email) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }

        Object principal = authentication.getPrincipal();
        if (!(principal instanceof UserDetails)) {
            return false;
        }

        String authenticatedUsername = ((UserDetails) principal).getUsername();

        // Username might be email in our system
        return userRepository.findByEmail(email)
                .map(user -> user.getUsername().equals(authenticatedUsername) ||
                        user.getEmail().equals(authenticatedUsername))
                .orElse(false);
    }
}
