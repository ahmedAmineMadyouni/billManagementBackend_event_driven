package tn.iteam.auditqueryservice.dto;

import lombok.*;

import java.util.List;

/**
 * Audit Statistics DTO
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuditStatistics {

    private Long totalLogs;
    private Long logsLast24Hours;
    private Long logsLast7Days;
    private List<ActionCount> actionCounts;
    private List<ServiceCount> serviceCounts;

    @Getter
    @Setter
    @AllArgsConstructor
    public static class ActionCount {
        private String action;
        private Long count;
    }

    @Getter
    @Setter
    @AllArgsConstructor
    public static class ServiceCount {
        private String serviceName;
        private Long count;
    }
}
