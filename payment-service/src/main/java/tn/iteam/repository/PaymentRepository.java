package tn.iteam.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import tn.iteam.common.model.PaymentStatus;
import tn.iteam.dao.Payment;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, Long> {

    /**
     * Find payment by idempotency key (for idempotent requests)
     */
    Optional<Payment> findByIdempotencyKey(String idempotencyKey);

    /**
     * Check if idempotency key exists
     */
    boolean existsByIdempotencyKey(String idempotencyKey);

    /**
     * Find payments by client ID
     */
    List<Payment> findByClientId(Long clientId);

    /**
     * Find payments by status
     */
    List<Payment> findByStatus(PaymentStatus status);

    /**
     * Find all payments by client ID with pagination
     */
    Page<Payment> findByClientId(Long clientId, Pageable pageable);

    /**
     * Find payments by client and status
     */
    Page<Payment> findByClientIdAndStatus(Long clientId, PaymentStatus status, Pageable pageable);

    /**
     * Find recent payments by client (last 30 days)
     */
    @Query("SELECT p FROM Payment p WHERE p.clientId = :clientId " +
            "AND p.createdAt >= :startDate ORDER BY p.createdAt DESC")
    List<Payment> findRecentPaymentsByClient(
            @Param("clientId") Long clientId,
            @Param("startDate") LocalDateTime startDate
    );

    /**
     * Count payments by status for a client
     */
//    long countByClientIdAndStatus(Long clientId, PaymentStatus status);

    /**
     * Count payments by status for client
     */
    @Query("SELECT COUNT(p) FROM Payment p WHERE p.clientId = :clientId " +
            "AND p.status = :status")
    Long countByClientIdAndStatus(
            @Param("clientId") Long clientId,
            @Param("status") PaymentStatus status);

    /**
     * Find pending payments that need retry
     */
    @Query("SELECT p FROM Payment p WHERE p.status = 'PENDING' " +
            "AND p.retryCount < 3 AND p.createdAt < :cutoffTime")
    List<Payment> findPendingPaymentsForRetry(@Param("cutoffTime") LocalDateTime cutoffTime);


    /**
     * Find failed payments that can be retried
     */
    @Query("SELECT p FROM Payment p WHERE p.status = 'FAILED' " +
            "AND p.retryCount < :maxRetries " +
            "AND p.lastRetryAt < :retryAfter")
    List<Payment> findFailedPaymentsForRetry(
            @Param("maxRetries") int maxRetries,
            @Param("retryAfter") LocalDateTime retryAfter);

    /**
     * Find pending payments older than specified time
     */
    @Query("SELECT p FROM Payment p WHERE p.status = 'PENDING' " +
            "AND p.createdAt < :olderThan")
    List<Payment> findStalePendingPayments(@Param("olderThan") LocalDateTime olderThan);

    /**
     * Get payment statistics by client
     */
    @Query("SELECT p.status, COUNT(p) FROM Payment p " +
            "WHERE p.clientId = :clientId GROUP BY p.status")
    List<Object[]> getPaymentStatisticsByClient(@Param("clientId") Long clientId);

    /**
     * Calculate total amount spent by client
     */
    @Query("SELECT COALESCE(SUM(p.totalAmount), 0) FROM Payment p " +
            "WHERE p.clientId = :clientId AND p.status = 'COMPLETED'")
    Double getTotalAmountSpentByClient(@Param("clientId") Long clientId);



}
