package tn.iteam.usermanagementservice.services;

import org.springframework.http.ResponseEntity;
import tn.iteam.common.dto.*;
import tn.iteam.common.dto.UserDTO;

public interface AuthService {
    ResponseEntity<?> login(LoginRequestDTO loginRequest);
    LoginResponseDTO loginAdmin(LoginRequestDTO loginRequest);
    ClientDTO signupClient(ClientRegisterRequest signupRequest);
    UserDTO signupAdmin(RegisterUserDto utilisateurDTO);
    void changeAdminPassword(ChangePasswordRequestDTO changePasswordRequest);
    void changePassword(String email, String oldPassword, String newPassword);
    LoginResponseDTO refreshToken(String refreshToken);
    void unlockUserAccount(String email);
}
