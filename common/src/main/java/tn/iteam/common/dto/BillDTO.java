package tn.iteam.common.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import tn.iteam.common.model.BillStatus;
import tn.iteam.common.model.BillType;

import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * DTO for Bill entity (implements Serializable for Redis caching)
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class BillDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long idBill;
    private Long refBill;
    private String description;
    private Double montant;
    private BillType type;
    private BillStatus status;
    private String provider;
    private String currency;

    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate dueDate;

    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate issueDate;

    private String rawResponse;
    private String standardizedData;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime createdAt;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime updatedAt;

    // Client info (minimal to avoid circular references)
    private Long clientId;
    private String clientName;
}
