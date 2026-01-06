package tn.iteam.usermanagementservice.services.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.iteam.common.events.AuditEvent;
import tn.iteam.common.model.Role;
import tn.iteam.usermanagementservice.dao.Client;
import tn.iteam.usermanagementservice.dao.User;
import tn.iteam.common.dto.UserDTO;
import tn.iteam.usermanagementservice.repositories.ClientRepository;
import tn.iteam.usermanagementservice.repositories.UserRepository;
import tn.iteam.usermanagementservice.services.UserService;
import tn.iteam.usermanagementservice.exceptions.ResourceNotFoundException;
import tn.iteam.usermanagementservice.exceptions.UserAlreadyExistsException;
import tn.iteam.usermanagementservice.mapper.UserMapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
@Slf4j
@Transactional
public class UserServiceImpl implements UserService {

    private static final String AUDIT_TOPIC = "audit-events";
    private static final int MAX_FAILED_ATTEMPTS = 5;

    private final UserRepository userRepository;
    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final ClientRepository clientRepository;

    public UserServiceImpl(UserRepository userRepository, UserMapper userMapper, PasswordEncoder passwordEncoder, KafkaTemplate<String, Object> kafkaTemplate, ClientRepository clientRepository) {
        this.userRepository = userRepository;
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.kafkaTemplate = kafkaTemplate;
        this.clientRepository = clientRepository;
    }


    @Override
    public UserDTO createUser(UserDTO userDTO) {
        log.info("Creating new user with username: " + userDTO.getUsername());
        // Check if user already exists
        if (userRepository.findByUsername(userDTO.getUsername()).isPresent()) {
            log.error("User with username: " + userDTO.getUsername() + " already exists");
            throw new UserAlreadyExistsException("User with username: " + userDTO.getUsername() + " already exists");
        }

        if (userRepository.findByEmail(userDTO.getEmail()).isPresent()) {
            log.error("User with username: " + userDTO.getUsername() + " already exists");
            throw new UserAlreadyExistsException("User with username: " + userDTO.getUsername() + " already exists");
        }
        User user = userMapper.toEntity(userDTO);
        user.setPassword(passwordEncoder.encode(user.getPassword()));
        user.setEnabled(true);
        user.setAccountNonLocked(true);
        user.setAccountNonExpired(true);
        user.setCredentialsNonExpired(true);
        user.setFailedLoginAttempts(0);
        User saveUser = userRepository.save(user);
        log.info("User created successfully with Id :{} ",saveUser.getIdUtilisateur());
        // Publish audit event
        publishAuditEvent("USER_CREATED", saveUser.getUsername(),
                "User created: " + saveUser.getUsername());


        return userMapper.toDTO(saveUser);
    }

    @Override
    @Transactional(readOnly = true)
    public UserDTO getUserById(Long id) {
        log.info("Fetching user with ID: {}", id);
        User user = userRepository.findById(id).orElseThrow(() ->
                new ResourceNotFoundException("User with ID: " + id + " not found"));
        publishAuditEvent("USER_VIEWED", user.getUsername(),
                "User profile viewed: " + id);

        return userMapper.toDTO(user);
    }

    @Override
    @Transactional(readOnly = true)
    public UserDTO getUserByUsername(String username) {
        log.info("Fetching user with username: {}", username);
        User user = userRepository.findByUsername(username).orElseThrow(() ->
                new ResourceNotFoundException("User with username: " + username + " not found"));
        publishAuditEvent("USER_VIEWED", user.getUsername(),
                "User profile viewed: " + username);
        return userMapper.toDTO(user);
    }

    @Override
    @Transactional(readOnly = true)
    public UserDTO getUserByEmail(String email) {
        log.info("Fetching user with email: {}", email);
        User user = userRepository.findByEmail(email).orElseThrow(() ->
                new ResourceNotFoundException("User with email: " + email + " not found"));
        publishAuditEvent("USER_VIEWED", user.getEmail(),
                "User profile viewed: " + email);
        return userMapper.toDTO(user);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<UserDTO> getAllUsers(Pageable pageable) {
        log.info("Fetching all users - Page: {}, Size: {}", pageable.getPageNumber(), pageable.getPageSize());
        Page<User> users = userRepository.findAll(pageable);
        publishAuditEvent("USERS_LIST_VIEWED", "SYSTEM",
                "Users list viewed - Total: " + users.getTotalElements());

        return users.map(userMapper::toDTO);
    }

    @Override
    public UserDTO updateUser(Long id, UserDTO userDTO) {
        log.info("Updating user with ID: {}", id);
        User existingUser = userRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("User with ID: " + id + " not found"));
        // Check if username is being changed and if it's already taken
        if (!existingUser.getUsername().equals(userDTO.getUsername())) {
            if (userRepository.findByUsername(userDTO.getUsername()).isPresent()) {
                throw new UserAlreadyExistsException("Username already exists: " + userDTO.getUsername());
            }
        }

        // Check if email is being changed and if it's already taken
        if (!existingUser.getEmail().equals(userDTO.getEmail())) {
            if (userRepository.findByEmail(userDTO.getEmail()).isPresent()) {
                throw new UserAlreadyExistsException("Email already exists: " + userDTO.getEmail());
            }
        }
        // Update fields
        existingUser.setUsername(userDTO.getUsername());
        existingUser.setEmail(userDTO.getEmail());

        if (userDTO.getPassword() != null && !userDTO.getPassword().isEmpty()) {
            existingUser.setPassword(passwordEncoder.encode(userDTO.getPassword()));
        }

        User updatedUser = userRepository.save(existingUser);
        log.info("User updated successfully: {}", updatedUser.getUsername());
        publishAuditEvent("USER_UPDATED", updatedUser.getUsername(),
                "User profile updated: " + id);

        return userMapper.toDTO(updatedUser);
    }

    @Override
    public void deleteUser(Long id) {
        log.info("Deleting user with ID: {}", id);

        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + id));

        // Soft delete - just disable the account
        user.setEnabled(false);
        userRepository.save(user);

        log.info("User disabled successfully: {}", user.getUsername());

        publishAuditEvent("USER_DELETED", user.getUsername(),
                "User account disabled: " + id);
    }

    @Override
    public UserDTO toggleUserStatus(Long id, boolean enabled) {
        log.info("Toggling user status for ID: {} to {}", id, enabled);

        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + id));

        user.setEnabled(enabled);
        User updatedUser = userRepository.save(user);

        log.info("User status updated: {} - Enabled: {}", user.getUsername(), enabled);

        publishAuditEvent("USER_STATUS_CHANGED", user.getUsername(),
                "User status changed to: " + (enabled ? "ENABLED" : "DISABLED"));

        return userMapper.toDTO(updatedUser);
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserDTO> getUsersByRole(String roleName) {
        log.info("Fetching users by role: {}", roleName);

        try {
            Role role = Role.valueOf(roleName.toUpperCase());
            List<User> users = userRepository.findAll().stream()
                    .filter(user -> user.getRole() == role)
                    .collect(Collectors.toList());

            return users.stream().map(userMapper::toDTO).collect(Collectors.toList());
        } catch (IllegalArgumentException e) {
            log.error("Invalid role name: {}", roleName);
            throw new IllegalArgumentException("Invalid role : " + roleName);
        }
    }

    @Override
    public void resetFailedLoginAttempts(String username) {
        log.info("Resetting failed login attempts for user: {}", username);

        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + username));

        user.setFailedLoginAttempts(0);
        user.setAccountNonLocked(true);
        userRepository.save(user);

        log.info("Failed login attempts reset for user: {}", username);
        publishAuditEvent("USER_LOGIN_ATTEMPTS_CHANGED", user.getUsername(),
                "User failed login attempts reset to: " + 0);
    }

    @Override
    public void incrementFailedLoginAttempts(String username) {
        log.info("Incrementing failed login attempts for user: {}", username);

        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + username));

        int attempts = user.getFailedLoginAttempts() + 1;
        user.setFailedLoginAttempts(attempts);

        if (attempts >= MAX_FAILED_ATTEMPTS) {
            user.setAccountNonLocked(false);
            log.warn("User account locked due to too many failed attempts: {}", username);

            publishAuditEvent("USER_ACCOUNT_LOCKED", username,
                    "Account locked after " + MAX_FAILED_ATTEMPTS + " failed login attempts");
        }

        userRepository.save(user);

        publishAuditEvent("FAILED_LOGIN_ATTEMPT", username,
                "Failed login attempt #" + attempts);
    }

    @Override
    public void lockUserAccount(String username) {
        log.info("Locking user account: {}", username);

        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + username));

        user.setAccountNonLocked(false);
        userRepository.save(user);

        log.info("User account locked: {}", username);

        publishAuditEvent("USER_ACCOUNT_LOCKED_MANUALLY", username,
                "User account manually locked by admin");
    }

    @Override
    public Client getClientById(Long id) {
        log.info("Fetching client with ID: {}", id);
        Client client = clientRepository.findById(id).orElseThrow(() ->
                new ResourceNotFoundException("Client with ID: " + id + " not found"));
        publishAuditEvent("USER_VIEWED", client.getUsername(),
                "Client profile viewed: " + id);

        return client;
    }

    /**
     * Publish audit event to Kafka
     */
    private void publishAuditEvent(String action, String username, String details) {
        try {
            AuditEvent auditEvent = AuditEvent.builder()
                    .action(action)
                    .username(username)
                    .timestamp(LocalDateTime.now())
                    .details(details)
                    .serviceName("user-management-service")
                    .build();
            kafkaTemplate.send(AUDIT_TOPIC, username, auditEvent);
            log.debug("Audit event published: {} for user: {}", action, username);
        } catch (Exception e) {
            log.error("Failed to publish audit event for action: {} - Error: {}", action, e.getMessage());
        }
    }
}
