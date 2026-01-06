package tn.iteam.billaggregatorservice.dao;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import tn.iteam.common.dto.ClientInfo;
import tn.iteam.common.model.BillStatus;
import tn.iteam.common.model.BillType;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Bill {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idBill;

    @Column(nullable = false, unique = true)
    private Long refBill;

    private String description;

    @Column(nullable = true)
    private Double montant;

    @Enumerated(EnumType.STRING)
    private BillType type;

    @Enumerated(EnumType.STRING)
    private BillStatus status = BillStatus.PENDING;

    // Reference client by ID only, not as entity
    @Column(name = "client_id")
    private Long clientId;  // Only store ID, not the entity

    private String provider;

    private String currency = "MAD";
    private LocalDate dueDate;
    private LocalDate issueDate;

    @Column(columnDefinition = "JSON")
    private String rawResponse; // Pour débogage

    @Column(columnDefinition = "JSON")
    private String standardizedData;

    @CreationTimestamp
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;

    // Transient field for client info (not persisted)
    @Transient
    private ClientInfo clientInfo; // DTO for client data
}
