package tn.iteam.common.dto;

import lombok.*;
import tn.iteam.common.model.BillStatus;
import tn.iteam.common.model.BillType;

import java.time.LocalDate;
import java.util.Map;

/**
 * Unified bill representation across all providers
 * Adapters map provider-specific responses to this format
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UnifiedBillDTO {
    // Provider information
    private String providerName;
    private BillType billType;
    private String providerBillId;

    // Client information
    private String clientIdentifier;
    private String clientName;

    // Bill details
    private String referenceNumber;
    private String description;
    private Double amount;
    private String currency;
    private BillStatus status;

    // Dates
    private LocalDate issueDate;
    private LocalDate dueDate;
    private LocalDate paymentDate;

    // Consumption details (for utilities)
    private ConsumptionDetails consumptionDetails;

    // Provider-specific data (stored as JSON)
    private Map<String, Object> providerSpecificData;



    @Getter
    @Setter
    @ToString
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ConsumptionDetails {
        private Double currentReading;
        private Double previousReading;
        private Double consumption;
        private String unit; // m³ for water, kWh for electricity
        private String meterNumber;
        private String billingPeriod;
    }
}
