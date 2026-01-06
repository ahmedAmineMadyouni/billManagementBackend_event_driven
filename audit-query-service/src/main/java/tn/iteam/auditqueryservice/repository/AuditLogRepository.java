package tn.iteam.auditqueryservice.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import tn.iteam.auditqueryservice.dao.AuditLog;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Audit Log Repository - READ Side (CQRS Query Service)
 */
@Repository
public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {
    /**
     * Find audit logs by username with pagination
     */
    Page<AuditLog> findByUsername(String username, Pageable pageable);

    /**
     * Find audit logs by action type
     */
    Page<AuditLog> findByAction(String action, Pageable pageable);

    /**
     * Find audit logs by service name
     */
    Page<AuditLog> findByServiceName(String serviceName, Pageable pageable);

    /**
     * Find audit logs within date range
     */
    Page<AuditLog> findByTimestampBetween(
            LocalDateTime startDate,
            LocalDateTime endDate,
            Pageable pageable
    );


    /**
     * Complex query with multiple filters
     */
    /**
     * Find audit logs with filters (flexible query)
     */
    @Query("SELECT a FROM AuditLog a WHERE " +
            "(:username IS NULL OR a.username = :username) AND " +
            "(:action IS NULL OR a.action = :action) AND " +
            "(:serviceName IS NULL OR a.serviceName = :serviceName) AND " +
            "(:startDate IS NULL OR a.timestamp >= :startDate) AND " +
            "(:endDate IS NULL OR a.timestamp <= :endDate)")
    Page<AuditLog> findByFilters(
            @Param("username") String username,
            @Param("action") String action,
            @Param("serviceName") String serviceName,
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate,
            Pageable pageable
    );

    /**
     * Get 10 recent audit logs for a user
     */
    List<AuditLog> findTop10ByUsernameOrderByTimestampDesc(String username);


    // ========================================
    // Statistics Queries
    // ========================================


    /**
     * Count audit logs by action type
     */
    @Query("SELECT a.action, COUNT(a) FROM AuditLog a GROUP BY a.action ORDER BY COUNT(a) DESC")
    List<Object[]> countByAction();


    /**
     * Get statistics by service name (last 7 days)
     */
    @Query("SELECT a.serviceName, COUNT(a) FROM AuditLog a " +
            "WHERE a.timestamp >= :since " +
            "GROUP BY a.serviceName ORDER BY COUNT(a) DESC")
    List<Object[]> getStatisticsByService(@Param("since") LocalDateTime since);


    // ========================================
    // ADDED: Idempotency Check for CQRS Event Sync
    // ========================================

    /**
     * Check if audit log already exists in READ database
     * Used to prevent duplicate entries when consuming AuditLogCreatedEvent
     *
     * Since WRITE and READ databases have different IDs, we check by
     * business key: username + action + timestamp (unique combination)
     */
    boolean existsByUsernameAndActionAndTimestamp(
            String username,
            String action,
            LocalDateTime timestamp
    );

    /**
     * Optional: If you want to track original ID from WRITE database
     * Uncomment and add originalLogId field to AuditLog entity
     */
     boolean existsByOriginalLogId(Long originalLogId);
}
