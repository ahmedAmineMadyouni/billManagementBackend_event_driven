package tn.iteam.common.model;


import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;


@Getter
@ToString
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class User {

    private Long idUtilisateur;

    private String username;

    private String email;

    private String password;


    private Role role;



    private LocalDateTime createdAt;



    private LocalDate updatedAt;

    private LocalDate lastLogin;
    private int failedLoginAttempts;
    private boolean enabled = true; // For UserDetails
    private boolean accountNonExpired = true;
    private boolean accountNonLocked = true;
    private boolean credentialsNonExpired = true;

}
