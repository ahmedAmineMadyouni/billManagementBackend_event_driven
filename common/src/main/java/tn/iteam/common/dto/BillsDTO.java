package tn.iteam.common.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.*;
import tn.iteam.common.model.BillStatus;
import tn.iteam.common.model.BillType;

import java.time.LocalDate;

// Common module - NO JPA annotations, just POJOs
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class BillsDTO {
    private Long id;
    private Long refBill;
    private String description;

    @PositiveOrZero(message = "Montant must be zero or positive")
    private Double montant;
    private BillType type;
    private BillStatus status;
    private Long clientId;
    private String provider;
    private String currency;
    private LocalDate dueDate;
    private LocalDate issueDate;
    private ClientInfo client; // Enriched data
}
