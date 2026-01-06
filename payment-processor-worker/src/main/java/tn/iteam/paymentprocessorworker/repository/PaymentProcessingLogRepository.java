package tn.iteam.paymentprocessorworker.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import tn.iteam.common.model.PaymentStatus;
import tn.iteam.paymentprocessorworker.dao.PaymentProcessingLog;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface PaymentProcessingLogRepository extends JpaRepository<PaymentProcessingLog, Long> {

    Optional<PaymentProcessingLog> findByPaymentId(Long paymentId);

    List<PaymentProcessingLog> findByClientId(Long clientId);

    List<PaymentProcessingLog> findByStatus(PaymentStatus status);

    @Query("SELECT p FROM PaymentProcessingLog p WHERE p.status = 'FAILED' " +
            "AND p.retryCount < :maxRetries " +
            "AND p.lastRetryAt < :retryAfter")
    List<PaymentProcessingLog> findFailedPaymentsForRetry(
            @Param("maxRetries") int maxRetries,
            @Param("retryAfter") LocalDateTime retryAfter);
}
