package tn.iteam.auditloggerworker.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import tn.iteam.auditloggerworker.dao.AuditLog;

import java.time.LocalDateTime;
import java.util.List;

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
     * Get recent audit logs for a user
     */
    List<AuditLog> findTop10ByUsernameOrderByTimestampDesc(String username);

    /**
     * Count audit logs by action type
     */
    @Query("SELECT a.action, COUNT(a) FROM AuditLog a GROUP BY a.action")
    List<Object[]> countByAction();

    /**
     * Get audit statistics by service
     */
    @Query("SELECT a.serviceName, COUNT(a) FROM AuditLog a " +
            "WHERE a.timestamp >= :startDate " +
            "GROUP BY a.serviceName")
    List<Object[]> getStatisticsByService(@Param("startDate") LocalDateTime startDate);
}
