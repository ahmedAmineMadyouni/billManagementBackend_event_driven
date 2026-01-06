package tn.iteam.usermanagementservice.dao;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.security.core.userdetails.UserDetails;


import java.util.ArrayList;
import java.util.List;

@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Client extends User implements UserDetails {

    @Column
    private String nom;
    @Column
    private String prenom;

    @Column(unique = true, nullable = false)
    private String cin;

    @Column
    private String phone;


//    @OneToMany(mappedBy = "client", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
//    private List<Bill> bills = new ArrayList<>();
}
