package tn.iteam.common.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ClientRegisterRequest {
    private String username;
    private String nom;
    private String cin;
    private String prenom;
    private String email;
    private String password;
    private String telephone;
    private String adresse;
    private String zip;
}
