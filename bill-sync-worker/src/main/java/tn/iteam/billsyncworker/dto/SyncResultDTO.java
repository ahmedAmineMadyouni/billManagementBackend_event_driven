package tn.iteam.billsyncworker.dto;

import lombok.*;

/**
 * Sync Result DTO
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SyncResultDTO {

    private Long clientId;
    private String provider;
    private Integer billsSynced;
    private Integer billsFailed;
    private Boolean success;
    private String errorMessage;
    private Long durationMs;
}
