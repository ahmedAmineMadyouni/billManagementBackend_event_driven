package tn.iteam.usermanagementservice.controller;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.iteam.common.dto.*;
import tn.iteam.common.dto.UserDTO;
import tn.iteam.usermanagementservice.services.AuthService;

@RequestMapping("/api/v1/auth")
@RestController
public class AuthenticationController {

    private final AuthService authService;

    public AuthenticationController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequestDTO loginRequest) {
        ResponseEntity<?> response = authService.login(loginRequest);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/login/admin")
    public ResponseEntity<LoginResponseDTO> loginAdmin(@Valid @RequestBody LoginRequestDTO loginRequest) {
        LoginResponseDTO response = authService.loginAdmin(loginRequest);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/signup/client")
    public ResponseEntity<ClientDTO> signupClient(@Valid @RequestBody ClientRegisterRequest utilisateurDTO) {
        ClientDTO clientDTO = authService.signupClient(utilisateurDTO);
        return ResponseEntity.ok(clientDTO);
    }

    @PostMapping("/signup/admin")
    public ResponseEntity<UserDTO> signupAdmin(@Valid @RequestBody RegisterUserDto utilisateurDTO) {
        UserDTO adminDTO = authService.signupAdmin(utilisateurDTO);
        return ResponseEntity.ok(adminDTO);
    }

    @PostMapping("/change-password")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<String> changePassword(@Valid @RequestBody ChangePasswordRequestDTO request) {
        authService.changePassword(request.getEmail(), request.getOldPassword(), request.getNewPassword());
        return ResponseEntity.ok("Password changed successfully");
    }


    @PostMapping("/admin/change-password")
    @PreAuthorize("isAuthenticated() and hasRole('ADMIN')")
    public ResponseEntity<String> changeAdminPassword(@Valid @RequestBody ChangePasswordRequestDTO request) {
        authService.changeAdminPassword(request);
        return ResponseEntity.ok("Password changed successfully");
    }

    @PostMapping("/refresh-token")
    public ResponseEntity<LoginResponseDTO> refreshToken(@RequestBody RefreshTokenRequestDTO request) {
        LoginResponseDTO response = authService.refreshToken(request.getRefreshToken());
        return ResponseEntity.ok(response);
    }
}
