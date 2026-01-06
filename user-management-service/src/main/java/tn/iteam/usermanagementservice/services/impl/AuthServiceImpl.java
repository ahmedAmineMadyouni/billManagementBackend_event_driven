package tn.iteam.usermanagementservice.services.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.iteam.common.dto.*;
import tn.iteam.common.events.AuditEvent;
import tn.iteam.common.model.*;
import tn.iteam.usermanagementservice.dao.Client;
import tn.iteam.usermanagementservice.dao.RefreshToken;
import tn.iteam.usermanagementservice.dao.User;
import tn.iteam.usermanagementservice.exceptions.UserAlreadyExistsException;
import tn.iteam.usermanagementservice.repositories.ClientRepository;
import tn.iteam.usermanagementservice.repositories.RefreshTokenRepository;
import tn.iteam.usermanagementservice.repositories.UserRepository;
import tn.iteam.usermanagementservice.security.CustomUserDetailsService;
import tn.iteam.common.security.JwtUtil;
import tn.iteam.usermanagementservice.services.AuthService;
import tn.iteam.usermanagementservice.services.ClientSyncService;
import tn.iteam.usermanagementservice.services.NotificationHelperService;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

@Service
@Slf4j
public class AuthServiceImpl implements AuthService {

    @Value("${kafka.topics.audit-events:audit-events}")
    private static String AUDIT_TOPIC;

    private static final int MAX_FAILED_ATTEMPTS = 6;
    private static final int FAILED_ATTEMPTS_NOTIFICATION_THRESHOLD = 3; // Notify after 3 failed attempts

    private final ClientRepository clientRepository;
    private final UserRepository adminRepository;
    private final AuthenticationManager authenticationManager;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final RefreshTokenRepository refreshTokenRepository;
    private final CustomUserDetailsService customUserDetailsService;
    private final NotificationHelperService notificationHelperService;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final ClientSyncService clientSyncService;

    public AuthServiceImpl(ClientRepository clientRepository, UserRepository adminRepository, AuthenticationManager authenticationManager, PasswordEncoder passwordEncoder, JwtUtil jwtUtil, RefreshTokenRepository refreshTokenRepository, CustomUserDetailsService customUserDetailsService, NotificationHelperService notificationHelperService, KafkaTemplate<String, Object> kafkaTemplate, ClientSyncService clientSyncService) {
        this.clientRepository = clientRepository;
        this.adminRepository = adminRepository;
        this.authenticationManager = authenticationManager;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
        this.refreshTokenRepository = refreshTokenRepository;
        this.customUserDetailsService = customUserDetailsService;
        this.notificationHelperService = notificationHelperService;
        this.kafkaTemplate = kafkaTemplate;
        this.clientSyncService = clientSyncService;
    }

    @Override
    @Transactional
    public ResponseEntity<?> login(LoginRequestDTO loginRequest) {
        log.info("Attempting login for identifier: {}", loginRequest.getIdentifier());
        Optional<Client> userOpt = clientRepository.findByUsername(loginRequest.getIdentifier());
        if (userOpt.isEmpty()) {
            throw new BadCredentialsException("Invalid credentials");
        }

        Client user =userOpt.get();

        // Check if account is locked
        if (!user.isAccountNonLocked()) {
            log.warn("Login attempt for locked account: {}", loginRequest.getIdentifier());
            return createErrorResponse(HttpStatus.FORBIDDEN, "Account is locked due to multiple failed login attempts. Please contact support.", "/api/v1/auth/login");
        }
        try {
            // Authenticate
            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(loginRequest.getIdentifier(), loginRequest.getPassword()));
            SecurityContextHolder.getContext().setAuthentication(authentication);

            // Update user on successful login
            user.setLastLogin(LocalDate.now());
            user.setFailedLoginAttempts(0);
            clientRepository.save(user);

            // Generate tokens
            UserDetails userDetails = (UserDetails) authentication.getPrincipal();
            String token = jwtUtil.generateToken(userDetails);
            String refreshToken = jwtUtil.generateRefreshToken(userDetails);

            // Save refresh token
            RefreshToken refreshTokenEntity = new RefreshToken();
            refreshTokenEntity.setToken(refreshToken);
            refreshTokenEntity.setExpiryDate(LocalDateTime.now().plusSeconds(jwtUtil.getRefreshExpiration()));
            refreshTokenEntity.setClient(user);
            refreshTokenRepository.save(refreshTokenEntity);

            log.info("Login successful for identifier: {}", loginRequest.getIdentifier());

            // Publish audit event
            publishAuditEvent("USER_AUTHENTICATED", user.getUsername(),
                    "User: " + user.getUsername()+" has been authenticated successfully."
                    + " with the following token: " + token
                    + " and the refresh token: " + refreshToken
            );
            return ResponseEntity.ok(new LoginResponseDTO(token, refreshToken));
        }catch (BadCredentialsException e) {
            // Increment failed attempts
            user.setFailedLoginAttempts(user.getFailedLoginAttempts() + 1);
            int attempts = user.getFailedLoginAttempts();

            // Lock account after MAX_FAILED_ATTEMPTS
            if (attempts >= MAX_FAILED_ATTEMPTS) {
                user.setAccountNonLocked(false);
                log.warn("Account locked due to {} failed login attempts: {}", attempts, loginRequest.getIdentifier());
                // Send notification about account lock
                notificationHelperService.createAccountLockedNotification(user);

                publishAuditEvent("ACCOUNT_LOCKED", user.getUsername(),
                        String.format("Account locked after %d failed login attempts", attempts));
            }
            // Send security alert after threshold
            else if (attempts >= FAILED_ATTEMPTS_NOTIFICATION_THRESHOLD) {
                // Send notification about failed login attempts
                notificationHelperService.createFailedLoginNotification(user, attempts);
            }
            clientRepository.save(user);
            publishAuditEvent("FAILED_LOGIN_ATTEMPT", loginRequest.getIdentifier(),
                    String.format("Failed login attempt #%d", attempts));
            return createErrorResponse(HttpStatus.UNAUTHORIZED, "Invalid credentials", "/api/v1/auth/login");
        }
    }

    @Override
    public LoginResponseDTO loginAdmin(LoginRequestDTO loginRequest) {
        log.info("Attempting admin login for identifier: {}", loginRequest.getIdentifier());
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(loginRequest.getIdentifier(), loginRequest.getPassword()));
        SecurityContextHolder.getContext().setAuthentication(authentication);

        UserDetails userDetails = (UserDetails) authentication.getPrincipal();
        String token = jwtUtil.generateToken(userDetails);
        String refreshToken = null;

        log.info("Login successful for identifier: {}", loginRequest.getIdentifier());
        publishAuditEvent("ADMIN_AUTHENTICATED", loginRequest.getIdentifier(),
                "Admin authenticated successfully");

        return new LoginResponseDTO(token, refreshToken);
    }

    @Override
    @Transactional
    public ClientDTO signupClient(ClientRegisterRequest signupRequest) {
        log.info("Attempting client signup for email: {}", signupRequest.getEmail());

        // Validation checks
        if (clientRepository.findByEmail(signupRequest.getEmail()).isPresent() ||
                adminRepository.findByEmail(signupRequest.getEmail()).isPresent()) {
            log.error("Email already exists: {}", signupRequest.getEmail());
            throw new UserAlreadyExistsException("Email already exists");
        }

        if (clientRepository.findByUsername(signupRequest.getUsername()).isPresent() ||
                adminRepository.findByUsername(signupRequest.getUsername()).isPresent()) {
            log.error("Username already exists: {}", signupRequest.getUsername());
            throw new UserAlreadyExistsException("Username already exists");
        }

        if (clientRepository.findByCin(signupRequest.getCin()).isPresent()){
            log.error("CIN already exists: {}", signupRequest.getCin());
            throw new UserAlreadyExistsException("CIN already exists");
        }
        // Create client
        Client client = new Client();
        client.setUsername(signupRequest.getUsername());
        client.setEmail(signupRequest.getEmail());
        client.setNom(signupRequest.getNom());
        client.setPrenom(signupRequest.getPrenom());
        /*if (!signupRequest.getPassword().matches("^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d).{8,}$")) {
            throw new RuntimeException("Password must be at least 8 characters with uppercase, lowercase, and digit");
        }*/
        client.setPassword(passwordEncoder.encode(signupRequest.getPassword()));
        client.setRole(Role.USER);
        client.setCin(signupRequest.getCin());
        client.setPhone(signupRequest.getTelephone());
        client.setFailedLoginAttempts(0);
        client.setAccountNonLocked(true);
        client.setAccountNonExpired(true);
        client.setCredentialsNonExpired(true);
        client.setCreatedAt(LocalDateTime.now());
        client.setEnabled(true);
        //        client.setBills(new ArrayList<>());

        client = clientRepository.save(client);
        log.info("Client created with ID: {}", client.getIdUtilisateur());

        // ✅ CRITICAL: Sync client to Provider Simulator
        // This enables bill generation for the new client
        try {
            clientSyncService.syncClientToSimulator(client);
            log.info("Client {} successfully synced to Provider Simulator", client.getIdUtilisateur());
        } catch (Exception e) {
            // Don't fail client creation if sync fails
            log.error("Failed to sync client {} to simulator, but client creation succeeded", client.getIdUtilisateur(), e);
        }
        // Publish notification event
        notificationHelperService.createClientCreatedNotification(client);

        log.info("Client created: {}", signupRequest.getEmail());
        publishAuditEvent("USER_CREATED", client.getUsername(),
                "User with this username:  " + client.getUsername()+" has been created successfully."
        );
        return mapToClientDTO(client);
    }

    @Override
    @Transactional
    public UserDTO signupAdmin(RegisterUserDto utilisateurDTO) {
        log.info("Attempting admin signup for username: {}", utilisateurDTO.getUsername());

        if (adminRepository.count() > 0) {
            throw new RuntimeException("Only one admin is allowed in the system");
        }

        if (adminRepository.findByEmail(utilisateurDTO.getEmail()).isPresent() ||
                clientRepository.findByEmail(utilisateurDTO.getEmail()).isPresent()) {
            throw new UserAlreadyExistsException("Email already exists");
        }

        User admin = new User();
        admin.setUsername(utilisateurDTO.getUsername()); // Use email as username
        admin.setEmail(utilisateurDTO.getEmail());
        admin.setEnabled(true);
        admin.setAccountNonExpired(true);
        admin.setAccountNonLocked(true);
        admin.setCredentialsNonExpired(true);
        admin.setPassword(passwordEncoder.encode(utilisateurDTO.getPassword()));
        admin.setRole(Role.ADMIN);
        admin = adminRepository.save(admin);

        log.info("Admin created: {}", utilisateurDTO.getUsername());
        publishAuditEvent("ADMIN_CREATED", admin.getUsername(),
                "Admin account created");
        return mapToAdminDTO(admin);
    }

    @Override
    @Transactional
    public void changeAdminPassword(ChangePasswordRequestDTO changePasswordRequest) {
        log.info("Attempting admin password change for email: {}", changePasswordRequest.getEmail());

        Optional<User> adminOpt = adminRepository.findByEmail(changePasswordRequest.getEmail());
        if (adminOpt.isEmpty()) {
            throw new RuntimeException("User not found");
        }
        User admin = adminOpt.get();
        if (!passwordEncoder.matches(changePasswordRequest.getOldPassword(), admin.getPassword())) {
            log.error("Invalid old password for admin: {}", changePasswordRequest.getEmail());
            throw new RuntimeException("Invalid old password");
        }
        admin.setPassword(passwordEncoder.encode(changePasswordRequest.getNewPassword()));
        adminRepository.save(admin);

        log.info("Password changed for admin: {}", changePasswordRequest.getEmail());
        publishAuditEvent("ADMIN_PASSWORD_CHANGED", admin.getUsername(),
                "Admin password changed");
    }

    @Override
    @Transactional
    public void changePassword(String email, String oldPassword, String newPassword) {
        log.info("Attempting password change for email: {}", email);

        Optional<Client> clientOpt = clientRepository.findByEmail(email);
        if (clientOpt.isEmpty()) {
            throw new RuntimeException("User not found");
        }

        Client client = clientOpt.get();
        if (!passwordEncoder.matches(oldPassword, client.getPassword())) {
            log.error("Invalid old password for client: {}", email);
            throw new RuntimeException("Invalid old password");
        }

        client.setPassword(passwordEncoder.encode(newPassword));
        clientRepository.save(client);

        // Publish notification event
        notificationHelperService.createPasswordUpdatedNotification(client);

        log.info("Password changed successfully for client: {}", email);

        publishAuditEvent("PASSWORD_CHANGED", client.getUsername(),
                "Client password changed");
    }

    @Override
    @Transactional
    public LoginResponseDTO refreshToken(String refreshToken) {
        log.info("Attempting token refresh");

        RefreshToken tokenEntity = refreshTokenRepository.findByToken(refreshToken)
                .orElseThrow(() -> {
                    log.error("Invalid refresh token");
                    return new RuntimeException("Invalid refresh token");
                });

        if (tokenEntity.getExpiryDate().isBefore(LocalDateTime.now())) {
            refreshTokenRepository.delete(tokenEntity);
            log.error("Refresh token expired");
            throw new RuntimeException("Refresh token expired");
        }

        UserDetails userDetails = customUserDetailsService.loadUserByUsername(tokenEntity.getClient().getEmail());
        String newAccessToken = jwtUtil.generateToken(userDetails);
        String newRefreshToken = jwtUtil.generateRefreshToken(userDetails);

        // Update refresh token
        tokenEntity.setToken(newRefreshToken);
        tokenEntity.setExpiryDate(LocalDateTime.now().plusSeconds(jwtUtil.getRefreshExpiration()));
        refreshTokenRepository.save(tokenEntity);
        log.info("Token refreshed for client: {}", userDetails.getUsername());
        return new LoginResponseDTO(newAccessToken, newRefreshToken);
    }

    @Override
    @Transactional
    public void unlockUserAccount(String email) {
        log.info("Attempting to unlock account for email: {}", email);

        Optional<Client> clientOpt = clientRepository.findByEmail(email);
        if (clientOpt.isEmpty()) {
            throw new RuntimeException("User not found");
        }

        Client client = clientOpt.get();
        client.setAccountNonLocked(true);
        client.setFailedLoginAttempts(0);
        clientRepository.save(client);

        // Publish notification event
        notificationHelperService.createClientAccountUnlockedNotification(client);

        log.info("Account unlocked for client: {}", email);

        publishAuditEvent("ACCOUNT_UNLOCKED", client.getUsername(),
                "Account manually unlocked by administrator");
    }

    private ClientDTO mapToClientDTO(Client client) {
        ClientDTO dto = new ClientDTO();
        dto.setId(client.getIdUtilisateur());
        dto.setFirstName(client.getNom());
        dto.setLastName(client.getPrenom());
        dto.setEmail(client.getEmail());
        dto.setPhone(client.getPhone());
        return dto;
    }

    private BillsDTO mapToBillsDTO(Bill bill) {
        BillsDTO dto = new BillsDTO();
        return dto;
    }

    private UserDTO mapToAdminDTO(User admin) {
        UserDTO dto = new UserDTO();
        dto.setIdUtilisateur(admin.getIdUtilisateur());
        dto.setEmail(admin.getEmail());
        dto.setUsername(admin.getUsername());
        return dto;
    }

    private ResponseEntity<?> createErrorResponse(HttpStatus status, String message, String path) {
        ErrorResponse error = new ErrorResponse();
        error.setTimestamp(LocalDateTime.now());
        error.setStatus(status.value());
        error.setError(status.getReasonPhrase());
        error.setMessage(message);
        error.setPath(path);
        return ResponseEntity.status(status).body(error);
    }

    private void validatePassword(String password) {
        if (!password.matches("^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[@$!%*?&])[A-Za-z\\d@$!%*?&]{8,}$")) {
            throw new RuntimeException("Password must be at least 8 characters with uppercase, lowercase, digit, and special character");
        }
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
