package tn.iteam.common.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import tn.iteam.common.model.BillType;

import java.io.Serial;
import java.io.Serializable;
import java.util.Map;

/**
 * DTO for bill summary statistics (implements Serializable for Redis config requirements)
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class BillSummaryDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private Long clientId;
    private Integer totalBills;
    private Double totalAmount;
    private Integer pendingBills;
    private Integer paidBills;
    private Integer overdueBills;
    private Map<BillType, Long> billsByType;
}
