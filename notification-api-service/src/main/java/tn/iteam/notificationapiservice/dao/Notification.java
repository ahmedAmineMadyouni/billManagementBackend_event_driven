package tn.iteam.notificationapiservice.dao;


import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import tn.iteam.common.model.NotificationType;

import java.time.LocalDateTime;

@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Notification {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idNotification;

    @Column(nullable = false)
    private String message;

    @Column(nullable = false, columnDefinition = "TIMESTAMP")
    private LocalDateTime dateEnvoi;

    private boolean isRead = false;

    @Enumerated(EnumType.STRING)
    private NotificationType notificationType;

//    @ManyToOne
//    @JoinColumn(name = "client_id", nullable = false)
//    private Client client;
    @Column(name = "client_id")
    private Long clientId;  // Reference by ID only

//    @OneToOne
//    @JoinColumn(name = "operation_id", unique = true)
//    private Operation operation;
//
//    @OneToOne
//    @JoinColumn(name = "virement_id", unique = true)
//    private Virement virement;
//
//    @ManyToOne
//    @JoinColumn(name = "compte_id")
//    private Compte compte;

    // Ensure only one of operation or virement is set
//    @PrePersist
//    @PreUpdate
//    private void validateAssociations() {
//        if (notificationType == NotificationType.CLIENT_CREATED || notificationType == NotificationType.CLIENT_UPDATED) {
//            return;
//        }else if ((operation != null && virement != null) || (operation != null && compte != null) || (virement != null && compte != null)  || (compte ==null && operation == null && virement == null)) {
//            throw new IllegalStateException("Notification must be associated with exactly one of Operation or Virement Or compte");
//        }
//    }
}
