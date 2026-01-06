package tn.iteam.common.dto;

import lombok.*;

import java.util.Map;

// DTO for client information (not entity)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ClientInfo {

    private Long id;
    private String nom;
    private String prenom;
    private String email;
    private String cin;
    private String phone;
    private Map<String, Object> otherDetails;
}
