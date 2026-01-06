package tn.iteam.usermanagementservice.services;

import tn.iteam.common.dto.UserDTO;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import tn.iteam.usermanagementservice.dao.Client;

import java.util.List;

public interface UserService {

    /**
     * Create a new user
     */
    UserDTO createUser(UserDTO userDTO);

    /**
     * Get user by ID
     */
    UserDTO getUserById(Long id);

    /**
     * Get user by username
     */
    UserDTO getUserByUsername(String username);

    /**
     * Get user by email
     */
    UserDTO getUserByEmail(String email);

    /**
     * Get all users with pagination
     */
    Page<UserDTO> getAllUsers(Pageable pageable);

    /**
     * Update user profile
     */
    UserDTO updateUser(Long id, UserDTO userDTO);

    /**
     * Delete user (soft delete - disable account)
     */
    void deleteUser(Long id);

    /**
     * Enable/Disable user account
     */
    UserDTO toggleUserStatus(Long id, boolean enabled);

    /**
     * Get all users by role
     */
    List<UserDTO> getUsersByRole(String roleName);

    /**
     * Reset failed login attempts
     */
    void resetFailedLoginAttempts(String username);

    /**
     * Increment failed login attempts
     */
    void incrementFailedLoginAttempts(String username);

    /**
     * Lock user account after too many failed attempts
     */
    void lockUserAccount(String username);

    /**
     *  get client for internal calls
     */

    Client getClientById(Long id);
}
