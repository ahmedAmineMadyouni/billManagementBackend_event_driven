package tn.iteam.common.events;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.*;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * Event published when bills are updated
 */
@Getter
@Setter
@ToString
@Builder
@NoArgsConstructor
@AllArgsConstructor

public class BillUpdateEvent {

    private Long clientId;
    private String eventType; // SYNC_REQUEST, SYNC_ALL, REFRESH_BILLS

    // For SYNC_REQUEST events - include all needed info
    private String provider; // WATER, ELECTRICITY, etc.
    private String accountNumber; // CIN, contract, email, etc.
    private String identifierType; // CIN, CONTRACT, EMAIL, etc.

    // For SYNC_ALL events - include all provider mappings
    private Map<String, String> providerMappings; // provider -> accountNumber

    // Metadata
    private String requestedBy; // username who requested
    private String reason; // Manual sync, scheduled, etc.

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime timestamp;

    // Old fields for backward compatibility
    private Long billId;
    private Integer billCount;
    private String oldStatus;
    private String newStatus;

    // Validation method
    public boolean isValidSyncRequest() {
        if ("SYNC_REQUEST".equals(eventType)) {
            return clientId != null &&
                    provider != null && !provider.isEmpty() &&
                    accountNumber != null && !accountNumber.isEmpty();
        } else if ("SYNC_ALL".equals(eventType)) {
            return clientId != null &&
                    providerMappings != null && !providerMappings.isEmpty();
        }
        return false;
    }
}
