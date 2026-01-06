package tn.iteam.auditqueryservice.controller;

import lombok.extern.slf4j.Slf4j;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import tn.iteam.auditqueryservice.dto.AuditQueryRequest;
import tn.iteam.auditqueryservice.dto.AuditResponse;
import tn.iteam.auditqueryservice.dto.AuditStatistics;
import tn.iteam.auditqueryservice.dto.PagedAuditResponse;
import tn.iteam.auditqueryservice.service.AuditQueryService;

import java.time.LocalDateTime;
import java.util.List;

/**
 * REST Controller for Audit Query Service
 * Provides endpoints to query and analyze audit logs
 */
@RestController
@RequestMapping("/api/v1/audit")
@Slf4j
public class AuditController {

    private final AuditQueryService auditQueryService;

    public AuditController(AuditQueryService auditQueryService) {
        this.auditQueryService = auditQueryService;
    }

    /**
     * Query audit logs with filters
     * GET /api/v1/audit?username=john&action=LOGIN&startDate=2024-01-01T00:00:00
     */
    @GetMapping
    public ResponseEntity<PagedAuditResponse> queryAuditLogs(
            @RequestParam(required = false) String username,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String serviceName,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endDate,
            @RequestParam(defaultValue = "0") Integer page,
            @RequestParam(defaultValue = "20") Integer size,
            @RequestParam(defaultValue = "timestamp") String sortBy,
            @RequestParam(defaultValue = "DESC") String sortDirection
    ) {
        log.info("Received audit query request: username={}, action={}, service={}, startDate={}, endDate={}",
                username, action, serviceName, startDate, endDate);

        AuditQueryRequest request = AuditQueryRequest.builder()
                .username(username)
                .action(action)
                .serviceName(serviceName)
                .startDate(startDate)
                .endDate(endDate)
                .page(page)
                .size(size)
                .sortBy(sortBy)
                .sortDirection(sortDirection)
                .build();

        PagedAuditResponse response = auditQueryService.queryAuditLogs(request);

        log.info("Returning {} audit logs (page {} of {})",
                response.getContent().size(), response.getCurrentPage() + 1, response.getTotalPages());

        return ResponseEntity.ok(response);
    }

    /**
     * Get audit logs by username
     * GET /api/v1/audit/user/{username}
     */
    @GetMapping("/user/{username}")
    public ResponseEntity<List<AuditResponse>> getAuditLogsByUsername(
            @PathVariable String username,
            @RequestParam(defaultValue = "50") int limit
    ) {
        log.info("Fetching audit logs for user: {}", username);

        List<AuditResponse> auditLogs = auditQueryService.getAuditLogsByUsername(username, limit);

        return ResponseEntity.ok(auditLogs);
    }

    /**
     * Get recent audit logs for a user
     * GET /api/v1/audit/user/{username}/recent
     */
    @GetMapping("/user/{username}/recent")
    public ResponseEntity<List<AuditResponse>> getRecentAuditLogs(
            @PathVariable String username
    ) {
        log.info("Fetching recent audit logs for user: {}", username);

        List<AuditResponse> auditLogs = auditQueryService.getRecentAuditLogs(username);

        return ResponseEntity.ok(auditLogs);
    }

    /**
     * Get audit statistics
     * GET /api/v1/audit/statistics
     */
    @GetMapping("/statistics")
    public ResponseEntity<AuditStatistics> getStatistics() {
        log.info("Fetching audit statistics");

        AuditStatistics statistics = auditQueryService.getStatistics();

        return ResponseEntity.ok(statistics);
    }

    /**
     * Search audit logs (POST with body for complex queries)
     * POST /api/v1/audit/search
     */
    @PostMapping("/search")
    public ResponseEntity<PagedAuditResponse> searchAuditLogs(
            @RequestBody AuditQueryRequest request
    ) {
        log.info("Received audit search request: {}", request);

        PagedAuditResponse response = auditQueryService.queryAuditLogs(request);

        return ResponseEntity.ok(response);
    }

    /**
     * Health check endpoint
     */
    @GetMapping("/health")
    public ResponseEntity<String> health() {
        return ResponseEntity.ok("Audit Query Service is running");
    }
}
