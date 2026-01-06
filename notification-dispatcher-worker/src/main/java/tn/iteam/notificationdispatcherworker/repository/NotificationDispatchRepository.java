package tn.iteam.notificationdispatcherworker.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import tn.iteam.notificationdispatcherworker.dao.DeliveryStatus;
import tn.iteam.notificationdispatcherworker.dao.NotificationDispatch;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface NotificationDispatchRepository extends JpaRepository<NotificationDispatch, Long> {

    /**
     * Find dispatches by client ID
     */
    List<NotificationDispatch> findByClientId(Long clientId);

    /**
     * Find dispatches by status
     */
    List<NotificationDispatch> findByStatus(DeliveryStatus status);

    /**
     * Find dispatches by client and status
     */
    List<NotificationDispatch> findByClientIdAndStatus(Long clientId, DeliveryStatus status);

    /**
     * Find failed dispatches that need retry
     */
    @Query("SELECT nd FROM NotificationDispatch nd WHERE nd.status = 'RETRY' " +
            "AND nd.retryCount < 3 AND nd.createdAt > :cutoffTime")
    List<NotificationDispatch> findPendingRetries(LocalDateTime cutoffTime);

    /**
     * Find dispatches by channel
     */
    List<NotificationDispatch> findByChannel(String channel);

    /**
     * Count dispatches by status
     */
    Long countByStatus(DeliveryStatus status);

    /**
     * Count dispatches by client and status
     */
    Long countByClientIdAndStatus(Long clientId, DeliveryStatus status);
}
