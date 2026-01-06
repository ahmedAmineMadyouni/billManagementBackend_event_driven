package tn.iteam.usermanagementservice.mapper;

import org.springframework.stereotype.Component;
import tn.iteam.common.model.Role;
import tn.iteam.usermanagementservice.dao.User;
import tn.iteam.common.dto.UserDTO;

@Component
public class UserMapper {

    /**
     * Convert User entity to UserDTO
     */
    public UserDTO toDTO(User user) {
        if (user == null) {
            return null;
        }
        UserDTO dto = new UserDTO();
        dto.setIdUtilisateur(user.getIdUtilisateur());
        dto.setUsername(user.getUsername());
        dto.setEmail(user.getEmail());
        dto.setRole(user.getRole() != null ? user.getRole().name() : null);
        dto.setEnabled(user.isEnabled());
        dto.setAccountNonLocked(user.isAccountNonLocked());
        dto.setAccountNonExpired(user.isAccountNonExpired());
        dto.setCredentialsNonExpired(user.isCredentialsNonExpired());
        dto.setFailedLoginAttempts(user.getFailedLoginAttempts());
        dto.setCreatedAt(user.getCreatedAt());
        dto.setUpdatedAt(user.getUpdatedAt());
        dto.setLastLogin(user.getLastLogin());

        return dto;
    }

    /**
     * Convert UserDTO to User entity
     */
    public User toEntity(UserDTO dto) {
        if (dto == null) {
            return null;
        }

        User user = new User();
        user.setIdUtilisateur(dto.getIdUtilisateur());
        user.setUsername(dto.getUsername());
        user.setEmail(dto.getEmail());
        user.setPassword(dto.getPassword());

        if (dto.getRole() != null) {
            user.setRole(Role.valueOf(dto.getRole().toUpperCase()));
        }
        user.setEnabled(dto.isEnabled());
        user.setAccountNonLocked(dto.isAccountNonLocked());
        user.setAccountNonExpired(dto.isAccountNonExpired());
        user.setCredentialsNonExpired(dto.isCredentialsNonExpired());
        user.setFailedLoginAttempts(dto.getFailedLoginAttempts());
        user.setLastLogin(dto.getLastLogin());

        return user;
    }

    /**
     * Update existing User entity from UserDTO
     */
    public void updateEntityFromDTO(UserDTO dto, User user) {
        if (dto == null || user == null) {
            return;
        }

        if (dto.getUsername() != null) {
            user.setUsername(dto.getUsername());
        }
        if (dto.getEmail() != null) {
            user.setEmail(dto.getEmail());
        }
        if (dto.getRole() != null) {
            user.setRole(Role.valueOf(dto.getRole().toUpperCase()));
        }
    }

}
