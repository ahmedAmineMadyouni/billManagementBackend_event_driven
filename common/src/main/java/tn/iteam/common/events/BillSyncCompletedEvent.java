package tn.iteam.common.events;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Event published by Bill Sync Worker after successfully syncing bills
 * Consumed by Bill Aggregator Service to update its database
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@ToString
public class BillSyncCompletedEvent {

    private Long clientId;
    private String provider; // WATER, ELECTRICITY, etc.
    private Integer billsSynced;
    private List<SyncedBillData> bills; // Simplified bill data for aggregation

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime timestamp;

    private String eventType; // SYNC_COMPLETED, SYNC_FAILED

    /**
     * Simplified bill data transferred between services
     */
    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SyncedBillData {
        private String externalBillId;
        private String provider;
        private String accountNumber;
        private Double amount;
        private String currency;
        private String dueDate; // ISO format used to be String
        private String issueDate; // ISO format used to be String
        private String status; // UNPAID, PAID, OVERDUE
        private String description;

        // Additional fields for better mapping
        private String clientName;
        private String providerName;
        private String billType;
        private String consumptionDetails;
        private String meterNumber;
        private String billingPeriod;
        private String rawProviderData;
        private Double consumption;
    }
}
