package tn.iteam.common.model;

import jakarta.persistence.*;
import lombok.*;
import tn.iteam.common.dto.ClientInfo;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString
public class Bill {
    private Long idBill;

    private Long refBill;

    private String description;

    private Double montant;

    @Enumerated(EnumType.STRING)
    private BillType type;

    @Enumerated(EnumType.STRING)
    private BillStatus status = BillStatus.PENDING;

    // Reference client by ID only, not as entity
    private Long clientId;  // Only store ID, not the entity

    private String provider;

    private String currency = "MAD";
    private LocalDate dueDate;
    private LocalDate issueDate;

//    @Column(columnDefinition = "JSON")
//    private String rawResponse; // Pour débogage
//
//    @Column(columnDefinition = "JSON")
//    private String standardizedData;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    // Transient field for client info (not persisted)
    @Transient
    private ClientInfo clientInfo; // DTO for client data
}
