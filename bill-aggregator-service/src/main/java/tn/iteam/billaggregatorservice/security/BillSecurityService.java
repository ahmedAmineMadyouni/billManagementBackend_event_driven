package tn.iteam.billaggregatorservice.security;

import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;
import tn.iteam.billaggregatorservice.dao.Bill;
import tn.iteam.billaggregatorservice.repositories.BillRepository;

/**
 * Security service to check bill ownership (authorization)
 * Removed FeignClient dependency
 *  * Now uses JWT claims and local bill ownership checks
 *  Works with existing JWT implementation from user-management-service
 *  * - JWT subject contains username (not client ID)
 *  * - Authentication principal is UserDetails (Client or User object)
 *  * - Client extends User and has idUtilisateur field
 *  *
 *  * Compatible with:
 *  * - Current: Custom JWT from user-management-service
 *  * - Future: Keycloak tokens via API Gateway
 */
@Component("billSecurity")
@Slf4j
public class BillSecurityService {

    private final BillRepository billRepository;

    public BillSecurityService(BillRepository billRepository) {
        this.billRepository = billRepository;
    }

    /**
     * Check if authenticated user is the owner of the client account
     * * How it works:
     *      * 1. Extract UserDetails from Authentication (populated by JwtAuthenticationFilter)
     *      * 2. UserDetails is the actual Client/User object (loaded by CustomUserDetailsService)
     *      * 3. For clients: Cast to get idUtilisateur and compare with requested clientId
     *      * 4. For admins: Always allow access
     */
    public boolean isClientOwner(Authentication authentication, Long clientId ) {
        if (authentication == null || !authentication.isAuthenticated()) {
            log.debug("Authentication is null or not authenticated");
            return false;
        }

        // Check if user is ADMIN - admins can access all client data
        if (hasRole(authentication, "ADMIN")) {
            log.debug("User has ADMIN role, allowing access to client: {}", clientId);
            return true;
        }

        Object principal = authentication.getPrincipal();

        // Handle JWT token (from Spring Security OAuth2)
        // The principal is UserDetails (Client or User object loaded by CustomUserDetailsService)
        if (!(principal instanceof UserDetails)) {
            log.debug("Principal is not UserDetails type");
            return false;
        }

        UserDetails userDetails = (UserDetails) principal;

        // Extract client ID from UserDetails
        // Since Client extends User, and both have idUtilisateur field
        Long authenticatedClientId = extractClientIdFromUserDetails(userDetails);

        if (authenticatedClientId == null) {
            log.warn("Could not extract client ID from UserDetails for username: {}",
                    userDetails.getUsername());
            return false;
        }
        boolean isOwner = authenticatedClientId.equals(clientId);
        log.debug("User with client ID {} attempting to access client ID {}: {}",
                authenticatedClientId, clientId, isOwner);

        return isOwner;
    }

    /**
     * Check if authenticated user owns the bill
     */
    public boolean isBillOwner(Authentication authentication, Long billId) {
        if (authentication == null || !authentication.isAuthenticated()) {
            log.debug("Authentication is null or not authenticated");
            return false;
        }

        // Check if user is ADMIN
        if (hasRole(authentication, "ADMIN")) {
            log.debug("User has ADMIN role, allowing access to bill: {}", billId);
            return true;
        }

        Object principal = authentication.getPrincipal();

        if (!(principal instanceof UserDetails)) {
            return false;
        }

        // Get bill from local database
        Bill bill = billRepository.findById(billId).orElse(null);
        if (bill == null) {
            log.warn("Bill not found: {}", billId);
            return false;
        }

        // Check if authenticated user owns the client account that owns the bill
        boolean isOwner = isClientOwner(authentication, bill.getClientId());

        log.debug("Bill {} belongs to client {}, User is owner: {}",
                billId, bill.getClientId(), isOwner);

        return isOwner;

    }


    /**
     * Extract client ID from UserDetails using reflection
     *
     * This works because:
     * - Client extends User
     * - Both have idUtilisateur field
     * - CustomUserDetailsService returns the actual Client/User object
     */
    private Long extractClientIdFromUserDetails(UserDetails userDetails) {
        try {
            // Try to get idUtilisateur field using reflection
            // This works for both Client and User classes
            var idField = userDetails.getClass().getDeclaredField("idUtilisateur");
            idField.setAccessible(true);
            Object idValue = idField.get(userDetails);

            if (idValue instanceof Long) {
                return (Long) idValue;
            } else if (idValue instanceof Number) {
                return ((Number) idValue).longValue();
            }

            log.warn("idUtilisateur field is not a number: {}", idValue);
            return null;

        } catch (NoSuchFieldException e) {
            log.error("UserDetails does not have idUtilisateur field. Class: {}",
                    userDetails.getClass().getName());
            return null;
        } catch (Exception e) {
            log.error("Error extracting client ID from UserDetails", e);
            return null;
        }
    }

    /**
     * Check if authentication has a specific role
     */
    private boolean hasRole(Authentication authentication, String role) {
        if (authentication == null) {
            return false;
        }

        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(auth ->
                        auth.equals("ROLE_" + role) ||
                                auth.equals(role));
    }
}
