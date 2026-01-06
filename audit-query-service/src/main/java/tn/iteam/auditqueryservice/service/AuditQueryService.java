package tn.iteam.auditqueryservice.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.iteam.auditqueryservice.dao.AuditLog;
import tn.iteam.auditqueryservice.dto.AuditQueryRequest;
import tn.iteam.auditqueryservice.dto.AuditResponse;
import tn.iteam.auditqueryservice.dto.AuditStatistics;
import tn.iteam.auditqueryservice.dto.PagedAuditResponse;
import tn.iteam.auditqueryservice.repository.AuditLogRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
@Slf4j
@Transactional(readOnly = true)
public class AuditQueryService {

    private final AuditLogRepository auditLogRepository;

    public AuditQueryService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    /**
     * Query audit logs with filters and pagination
     */
    public PagedAuditResponse queryAuditLogs(AuditQueryRequest request) {
        log.info("Querying audit logs with filters: username={}, action={}, service={}",
                request.getUsername(), request.getAction(), request.getServiceName());

        // Create pageable with sorting
        Sort sort = Sort.by(
                "DESC".equalsIgnoreCase(request.getSortDirection())
                        ? Sort.Direction.DESC
                        : Sort.Direction.ASC,
                request.getSortBy()
        );

        Pageable pageable = PageRequest.of(request.getPage(), request.getSize(), sort);

        // Query with filters
        Page<AuditLog> auditPage = auditLogRepository.findByFilters(
                request.getUsername(),
                request.getAction(),
                request.getServiceName(),
                request.getStartDate(),
                request.getEndDate(),
                pageable
        );

        // Convert to DTO
        List<AuditResponse> auditResponses = auditPage.getContent().stream()
                .map(this::convertToResponse)
                .collect(Collectors.toList());

        return PagedAuditResponse.builder()
                .content(auditResponses)
                .currentPage(auditPage.getNumber())
                .totalPages(auditPage.getTotalPages())
                .totalElements(auditPage.getTotalElements())
                .pageSize(auditPage.getSize())
                .hasNext(auditPage.hasNext())
                .hasPrevious(auditPage.hasPrevious())
                .build();
    }

    /**
     * Get audit logs by username
     */
    public List<AuditResponse> getAuditLogsByUsername(String username, int limit) {
        log.info("Fetching audit logs for username: {}", username);

        Pageable pageable = PageRequest.of(0, limit, Sort.by(Sort.Direction.DESC, "timestamp"));
        Page<AuditLog> auditPage = auditLogRepository.findByUsername(username, pageable);

        return auditPage.getContent().stream()
                .map(this::convertToResponse)
                .collect(Collectors.toList());
    }

    /**
     * Get recent audit logs for a user
     */
    public List<AuditResponse> getRecentAuditLogs(String username) {
        log.info("Fetching recent audit logs for username: {}", username);

        List<AuditLog> auditLogs = auditLogRepository
                .findTop10ByUsernameOrderByTimestampDesc(username);

        return auditLogs.stream()
                .map(this::convertToResponse)
                .collect(Collectors.toList());
    }

    /**
     * Get audit statistics
     */
    public AuditStatistics getStatistics() {
        log.info("Calculating audit statistics");

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime last24Hours = now.minusHours(24);
        LocalDateTime last7Days = now.minusDays(7);

        // Total logs
        long totalLogs = auditLogRepository.count();

        // Logs in last 24 hours
        long logsLast24Hours = auditLogRepository.findByTimestampBetween(
                last24Hours, now, Pageable.unpaged()
        ).getTotalElements();

        // Logs in last 7 days
        long logsLast7Days = auditLogRepository.findByTimestampBetween(
                last7Days, now, Pageable.unpaged()
        ).getTotalElements();

        // Action counts
        List<AuditStatistics.ActionCount> actionCounts = auditLogRepository.countByAction()
                .stream()
                .map(result -> new AuditStatistics.ActionCount(
                        (String) result[0],
                        (Long) result[1]
                ))
                .collect(Collectors.toList());

        // Service counts
        List<AuditStatistics.ServiceCount> serviceCounts = auditLogRepository
                .getStatisticsByService(last7Days)
                .stream()
                .map(result -> new AuditStatistics.ServiceCount(
                        (String) result[0],
                        (Long) result[1]
                ))
                .collect(Collectors.toList());

        return AuditStatistics.builder()
                .totalLogs(totalLogs)
                .logsLast24Hours(logsLast24Hours)
                .logsLast7Days(logsLast7Days)
                .actionCounts(actionCounts)
                .serviceCounts(serviceCounts)
                .build();
    }

    /**
     * Convert AuditLog entity to AuditResponse DTO
     */
    private AuditResponse convertToResponse(AuditLog auditLog) {
        return AuditResponse.builder()
                .id(auditLog.getId())
                .action(auditLog.getAction())
                .username(auditLog.getUsername())
                .timestamp(auditLog.getTimestamp())
                .details(auditLog.getDetails())
                .serviceName(auditLog.getServiceName())
                .ipAddress(auditLog.getIpAddress())
                .userAgent(auditLog.getUserAgent())
                .build();
    }
}
